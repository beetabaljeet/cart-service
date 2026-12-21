package com.ecommerce.cartservice;

import com.ecommerce.cartservice.product.ProductCopy;

import java.math.BigDecimal;

/** The five cereals with the ids and prices catalog's local profile loads. */
public final class TestData {

    private TestData() {
    }

    public static ProductCopy cornflakes() {
        return product("cornflakes", "Corn Flakes", "2.52", 100);
    }

    public static ProductCopy weetabix() {
        return product("weetabix", "Weetabix", "9.98", 100);
    }

    public static ProductCopy product(String id, String title, String price, int available) {
        return new ProductCopy(id, title, new BigDecimal(price), available, true, 1);
    }
}
