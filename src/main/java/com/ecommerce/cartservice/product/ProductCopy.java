package com.ecommerce.cartservice.product;

import java.math.BigDecimal;

/**
 * Cart service's copy of one catalog item: what catalog last said about its title, price and stock.
 * version is catalog's own version from item.updated, which only goes up. A copy read straight from catalog's
 * GET /products/{id} has version -1, so the next item.updated always replaces it.
 */
public record ProductCopy(String id, String title, BigDecimal price, int availableQuantity, boolean active,
                          long version) {

    public static final long FROM_CATALOG_READ = -1;
}
