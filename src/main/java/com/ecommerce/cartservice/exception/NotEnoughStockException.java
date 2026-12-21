package com.ecommerce.cartservice.exception;

public class NotEnoughStockException extends RuntimeException {

    public NotEnoughStockException(String product, int available, int wanted) {
        super(available <= 0
                ? product + " is out of stock"
                : product + " has only " + available + " left, " + wanted + " asked for");
    }
}
