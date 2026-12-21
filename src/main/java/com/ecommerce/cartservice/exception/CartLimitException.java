package com.ecommerce.cartservice.exception;

public class CartLimitException extends RuntimeException {

    public CartLimitException(String message) {
        super(message);
    }
}
