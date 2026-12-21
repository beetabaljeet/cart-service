package com.ecommerce.cartservice.exception;

public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(String product) {
        super("Product " + product + " is not in the catalog or is no longer sold");
    }
}
