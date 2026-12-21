package com.ecommerce.cartservice.identity;

import java.util.Objects;

/** Whose cart a request is about: a logged-in customer (token subject) or a guest (guestId cookie). */
public record CartOwner(Type type, String id) {

    public enum Type { USER, GUEST }

    public CartOwner {
        Objects.requireNonNull(type, "type");
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Cart owner id is required");
        }
    }

    public static CartOwner user(String userId) {
        return new CartOwner(Type.USER, userId);
    }

    public static CartOwner guest(String guestId) {
        return new CartOwner(Type.GUEST, guestId);
    }

    public boolean isGuest() {
        return type == Type.GUEST;
    }

    /** Redis key of this cart: cart:user:{userId} or cart:guest:{guestId}. */
    public String key() {
        return (type == Type.USER ? "cart:user:" : "cart:guest:") + id;
    }
}
