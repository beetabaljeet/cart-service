package com.ecommerce.cartservice.model;

/**
 * A line whose item catalog no longer sells. It stays in the cart so the app can tell the customer, but it is left
 * out of the items and totals, so checkout never orders it.
 */
public record UnavailableItem(String product, String title, int quantity) {
}
