package com.equalexperts.cart.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CartTest {

    private static CartItem item(String product, String price, int quantity) {
        return new CartItem(product, product, new BigDecimal(price), quantity);
    }

    @Test
    void emptyCartHasZeroTotals() {
        Cart cart = Cart.of(List.of());

        assertThat(cart.items()).isEmpty();
        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("0.00"));
        assertThat(cart.tax()).isEqualTo(new BigDecimal("0.00"));
        assertThat(cart.total()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void readmeExample() {
        // 2 x cornflakes @ 2.52 + 1 x weetabix @ 9.98
        Cart cart = Cart.of(List.of(item("cornflakes", "2.52", 2), item("weetabix", "9.98", 1)));

        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("15.02"));
        assertThat(cart.tax()).isEqualTo(new BigDecimal("1.88"));   // 1.8775 rounded up
        assertThat(cart.total()).isEqualTo(new BigDecimal("16.90"));
    }

    @Test
    void taxIsRoundedUpNotToNearest() {
        // 2.51 x 0.125 = 0.31375 -> 0.32 (rounding to nearest would give 0.31)
        Cart cart = Cart.of(List.of(item("cheerios", "2.51", 1)));

        assertThat(cart.tax()).isEqualTo(new BigDecimal("0.32"));
        assertThat(cart.total()).isEqualTo(new BigDecimal("2.83"));
    }

    @Test
    void anyFractionOfACentIsRoundedUp() {
        // 0.01 x 0.125 = 0.00125 -> 0.01
        Cart cart = Cart.of(List.of(item("sweet", "0.01", 1)));

        assertThat(cart.tax()).isEqualTo(new BigDecimal("0.01"));
        assertThat(cart.total()).isEqualTo(new BigDecimal("0.02"));
    }

    @Test
    void exactAmountsAreNotRounded() {
        // 8.00 x 0.125 = 1.00 exactly
        Cart cart = Cart.of(List.of(item("frosties", "4.00", 2)));

        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("8.00"));
        assertThat(cart.tax()).isEqualTo(new BigDecimal("1.00"));
        assertThat(cart.total()).isEqualTo(new BigDecimal("9.00"));
    }

    @Test
    void amountsAlwaysHaveTwoDecimalPlaces() {
        Cart cart = Cart.of(List.of(item("weetabix", "10", 1)));

        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("10.00"));
        assertThat(cart.tax()).isEqualTo(new BigDecimal("1.25"));
        assertThat(cart.total()).isEqualTo(new BigDecimal("11.25"));
    }

    @Test
    void lineTotalIsUnitPriceTimesQuantity() {
        assertThat(item("shreddies", "4.68", 3).lineTotal()).isEqualByComparingTo("14.04");
    }
}
