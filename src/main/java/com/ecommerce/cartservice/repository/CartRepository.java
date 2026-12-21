package com.ecommerce.cartservice.repository;

import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.model.CartLine;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Carts in Redis, one hash per cart: cart:user:{userId} or cart:guest:{guestId}. A cart holds only item ids and
 * quantities (fields q:{id}), plus the order lines were first added (p:{id}). Every change is one Lua script, so
 * the 3 pods can change the same cart at the same moment without losing an update.
 * <p>
 * The merge and order.confirmed scripts touch two keys. That is fine on ElastiCache without cluster mode (one
 * primary with replicas). With cluster mode on, both keys of a script must share a hash slot.
 */
@Repository
public class CartRepository {

    static final String PROCESSED_PREFIX = "cart:processed:";

    private static final RedisScript<Long> CHANGE_QUANTITY = script("change-quantity.lua");
    private static final RedisScript<Long> MERGE = script("merge-carts.lua");
    private static final RedisScript<Long> REMOVE_BOUGHT = script("remove-bought.lua");

    /** What change-quantity.lua answers when the change isn't allowed. */
    public static final long OVER_ITEM_LIMIT = -1;
    public static final long OVER_LINE_LIMIT = -2;

    private final StringRedisTemplate redis;

    public CartRepository(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** The cart's lines in the order they were first added. Empty if the cart doesn't exist or has expired. */
    public List<CartLine> findLines(CartOwner owner) {
        Map<Object, Object> fields = redis.opsForHash().entries(owner.key());
        Map<String, Integer> quantities = new HashMap<>();
        Map<String, Long> positions = new HashMap<>();
        fields.forEach((field, value) -> {
            String name = field.toString();
            if (name.startsWith("q:")) {
                quantities.put(name.substring(2), Integer.parseInt(value.toString()));
            } else if (name.startsWith("p:")) {
                positions.put(name.substring(2), Long.parseLong(value.toString()));
            }
        });
        List<CartLine> lines = new ArrayList<>();
        quantities.forEach((id, quantity) -> lines.add(new CartLine(id, quantity)));
        lines.sort(Comparator.comparing((CartLine l) -> positions.getOrDefault(l.product(), Long.MAX_VALUE))
                .thenComparing(CartLine::product));
        return lines;
    }

    public int quantityOf(CartOwner owner, String product) {
        Object value = redis.opsForHash().get(owner.key(), "q:" + product);
        return value == null ? 0 : Integer.parseInt(value.toString());
    }

    /** Adds to a line. Returns the new quantity, or {@link #OVER_ITEM_LIMIT} or {@link #OVER_LINE_LIMIT}. */
    public long add(CartOwner owner, String product, int quantity, Limits limits) {
        return change(owner, product, quantity, "add", limits);
    }

    /** Sets a line's quantity; 0 removes the line. Same answers as {@link #add}. */
    public long setQuantity(CartOwner owner, String product, int quantity, Limits limits) {
        return change(owner, product, quantity, "set", limits);
    }

    public void delete(CartOwner owner) {
        redis.delete(owner.key());
    }

    /**
     * Moves the guest cart into the customer's cart and deletes the guest cart. Returns how many guest lines didn't
     * fit because the customer's cart already had the most lines.
     */
    public long merge(CartOwner guest, CartOwner user, Limits limits) {
        Long dropped = redis.execute(MERGE, List.of(guest.key(), user.key()),
                Integer.toString(limits.maxQuantityPerItem()), Integer.toString(limits.maxItems()),
                Long.toString(limits.ttl().toSeconds()));
        return dropped == null ? 0 : dropped;
    }

    /**
     * Subtracts what an order bought, once per event id. Returns false if this event was already applied.
     */
    public boolean removeBought(CartOwner user, String eventId, List<CartLine> bought, Duration rememberEventFor) {
        List<String> args = new ArrayList<>();
        args.add(Long.toString(rememberEventFor.toSeconds()));
        for (CartLine line : bought) {
            args.add(line.product());
            args.add(Integer.toString(line.quantity()));
        }
        Long result = redis.execute(REMOVE_BOUGHT, List.of(user.key(), PROCESSED_PREFIX + eventId), args.toArray());
        return result != null && result >= 0;
    }

    private long change(CartOwner owner, String product, int quantity, String mode, Limits limits) {
        Long result = redis.execute(CHANGE_QUANTITY, List.of(owner.key()), product, Integer.toString(quantity), mode,
                Integer.toString(limits.maxQuantityPerItem()), Integer.toString(limits.maxItems()),
                Long.toString(limits.ttl().toSeconds()));
        if (result == null) {
            throw new IllegalStateException("Redis returned no result for the cart change");
        }
        return result;
    }

    private static RedisScript<Long> script(String name) {
        return RedisScript.of(new ClassPathResource("scripts/" + name), Long.class);
    }

    /** Limits for one change. ttl is the cart's expiry after the change; zero means it never expires. */
    public record Limits(int maxQuantityPerItem, int maxItems, Duration ttl) {
    }
}
