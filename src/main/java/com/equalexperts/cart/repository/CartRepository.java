package com.equalexperts.cart.repository;

import com.equalexperts.cart.model.CartItem;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Holds the cart's items in memory, keyed by product name, in the order they were first added.
 * There is no persistent storage: the cart lives as long as the application.
 */
@Repository
public class CartRepository {

    private final Map<String, CartItem> items = new LinkedHashMap<>();

    public synchronized Optional<CartItem> findByProduct(String product) {
        return Optional.ofNullable(items.get(product));
    }

    public synchronized CartItem save(CartItem item) {
        items.put(item.product(), item);
        return item;
    }

    public synchronized List<CartItem> findAll() {
        return List.copyOf(items.values());
    }

    public synchronized void deleteAll() {
        items.clear();
    }
}
