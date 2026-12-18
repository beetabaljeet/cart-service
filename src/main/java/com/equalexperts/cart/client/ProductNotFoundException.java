package com.equalexperts.cart.client;

public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(String productName) {
        super("Unknown product: " + productName);
    }
}
