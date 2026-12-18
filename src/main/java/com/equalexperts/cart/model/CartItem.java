package com.equalexperts.cart.model;

import java.math.BigDecimal;

/** One line in the cart: a product, its unit price and how many of it are in the cart. */
public record CartItem(String product, String title, BigDecimal unitPrice, int quantity) {

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public CartItem withAddedQuantity(int extra) {
        return new CartItem(product, title, unitPrice, quantity + extra);
    }
}
