package com.ecommerce.cartservice.model;

import java.math.BigDecimal;

/**
 * One line of the cart as GET /cart returns it, with catalog's current title and price. "product" is the catalog
 * item id; order service reads product, title, unitPrice and quantity. availableQuantity and stockStatus are hints.
 */
public record CartItem(String product, String title, BigDecimal unitPrice, int quantity, int availableQuantity,
                       StockStatus stockStatus) {

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
