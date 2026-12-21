package com.ecommerce.cartservice.service;

import com.ecommerce.cartservice.config.AppProperties;
import com.ecommerce.cartservice.exception.CartLimitException;
import com.ecommerce.cartservice.exception.NotEnoughStockException;
import com.ecommerce.cartservice.exception.ProductNotFoundException;
import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.model.Cart;
import com.ecommerce.cartservice.model.CartItem;
import com.ecommerce.cartservice.model.CartLine;
import com.ecommerce.cartservice.model.StockStatus;
import com.ecommerce.cartservice.model.UnavailableItem;
import com.ecommerce.cartservice.product.ProductCatalog;
import com.ecommerce.cartservice.product.ProductCopy;
import com.ecommerce.cartservice.repository.CartRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Guest and customer carts. A cart stores only item ids and quantities; every read prices it from the local copy
 * of catalog, so the cart always shows catalog's current price and order service checks out at that price.
 */
@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);

    private final CartRepository carts;
    private final ProductCatalog catalog;
    private final AppProperties properties;

    public CartService(CartRepository carts, ProductCatalog catalog, AppProperties properties) {
        this.carts = carts;
        this.catalog = catalog;
        this.properties = properties;
    }

    public Cart getCart(CartOwner owner) {
        List<CartLine> lines = carts.findLines(owner);
        if (lines.isEmpty()) {
            return Cart.empty();
        }
        Map<String, ProductCopy> products = catalog.findAll(lines.stream().map(CartLine::product).toList());
        int lowStock = properties.cart().lowStockThreshold();
        List<CartItem> items = new ArrayList<>();
        List<UnavailableItem> unavailable = new ArrayList<>();
        for (CartLine line : lines) {
            ProductCopy product = products.get(line.product());
            if (product == null || !product.active()) {
                unavailable.add(new UnavailableItem(line.product(), product == null ? null : product.title(),
                        line.quantity()));
            } else {
                items.add(new CartItem(line.product(), product.title(), product.price(), line.quantity(),
                        product.availableQuantity(),
                        StockStatus.of(product.availableQuantity(), true, lowStock)));
            }
        }
        return Cart.of(items, unavailable);
    }

    /** Adds to an item's quantity. Adding an item already in the cart adds to its line. */
    public Cart addItem(CartOwner owner, String product, int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("Quantity must be at least 1");
        }
        checkStock(product, carts.quantityOf(owner, product) + quantity);
        check(carts.add(owner, product, quantity, limits(owner)), product);
        return getCart(owner);
    }

    /** Sets an item's quantity; 0 removes it. */
    public Cart setQuantity(CartOwner owner, String product, int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("Quantity can't be negative");
        }
        if (quantity > 0) {
            checkStock(product, quantity);
        }
        check(carts.setQuantity(owner, product, quantity, limits(owner)), product);
        return getCart(owner);
    }

    public Cart removeItem(CartOwner owner, String product) {
        carts.setQuantity(owner, product, 0, limits(owner));
        return getCart(owner);
    }

    public void clear(CartOwner owner) {
        carts.delete(owner);
    }

    /**
     * After login: moves the guest cart into the customer's cart, adding quantities of items in both, and deletes
     * the guest cart. Calling it again, or with no guest cart, changes nothing.
     */
    public Cart merge(String userId, String guestId) {
        CartOwner user = CartOwner.user(userId);
        if (guestId != null) {
            long dropped = carts.merge(CartOwner.guest(guestId), user, limits(user));
            if (dropped > 0) {
                log.info("{} guest cart lines didn't fit into the customer's cart", dropped);
            }
        }
        return getCart(user);
    }

    /**
     * order.confirmed: catalog reserved the stock, so the bought items leave the customer's cart. Returns false if
     * this event was already applied.
     */
    public boolean removeBoughtItems(String eventId, String customerId, List<CartLine> bought) {
        boolean applied = carts.removeBought(CartOwner.user(customerId), eventId, bought,
                properties.events().processedTtl());
        if (!applied) {
            log.debug("order.confirmed {} was already applied", eventId);
        }
        return applied;
    }

    /**
     * Stops items catalog doesn't sell from going into a cart, and quantities over the stock catalog last reported.
     * Stock here is a hint: catalog's reservation at checkout is the real check.
     */
    private void checkStock(String product, int wanted) {
        ProductCopy copy = catalog.find(product)
                .filter(ProductCopy::active)
                .orElseThrow(() -> new ProductNotFoundException(product));
        if (copy.availableQuantity() < wanted) {
            throw new NotEnoughStockException(product, copy.availableQuantity(), wanted);
        }
    }

    private void check(long result, String product) {
        AppProperties.Cart limits = properties.cart();
        if (result == CartRepository.OVER_ITEM_LIMIT) {
            throw new CartLimitException("A cart can hold at most " + limits.maxQuantityPerItem() + " of " + product);
        }
        if (result == CartRepository.OVER_LINE_LIMIT) {
            throw new CartLimitException("A cart can hold at most " + limits.maxItems() + " different items");
        }
    }

    private CartRepository.Limits limits(CartOwner owner) {
        AppProperties.Cart cart = properties.cart();
        return new CartRepository.Limits(cart.maxQuantityPerItem(), cart.maxItems(),
                owner.isGuest() ? cart.guestTtl() : cart.userTtl());
    }
}
