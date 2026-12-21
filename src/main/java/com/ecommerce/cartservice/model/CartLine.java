package com.ecommerce.cartservice.model;

/** A line as stored in Redis: only the catalog item id and the quantity. Prices are never stored in the cart. */
public record CartLine(String product, int quantity) {
}
