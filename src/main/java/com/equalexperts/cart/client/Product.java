package com.equalexperts.cart.client;

import java.math.BigDecimal;

/** A product as returned by the price API, e.g. {"title": "Corn Flakes", "price": 2.52}. */
public record Product(String title, BigDecimal price) {
}
