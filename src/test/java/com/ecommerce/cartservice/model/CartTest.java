package com.ecommerce.cartservice.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CartTest {

    @Test
    void readmeExample() {
        Cart cart = Cart.of(List.of(item("cornflakes", "2.52", 2), item("weetabix", "9.98", 1)), List.of());

        assertThat(cart.subtotal()).isEqualByComparingTo("15.02");
        assertThat(cart.tax()).isEqualByComparingTo("1.88");
        assertThat(cart.total()).isEqualByComparingTo("16.90");
    }

    @Test
    void taxIsRoundedUpToTwoDecimals() {
        // 2.51 x 12.5% = 0.31375
        Cart cart = Cart.of(List.of(item("x", "2.51", 1)), List.of());

        assertThat(cart.tax()).isEqualByComparingTo("0.32");
        assertThat(cart.total()).isEqualByComparingTo("2.83");
    }

    @Test
    void emptyCartIsZero() {
        Cart cart = Cart.empty();

        assertThat(cart.items()).isEmpty();
        assertThat(cart.subtotal()).isEqualByComparingTo("0.00");
        assertThat(cart.tax()).isEqualByComparingTo("0.00");
        assertThat(cart.total()).isEqualByComparingTo("0.00");
    }

    @Test
    void unavailableItemsAreNotInTheTotals() {
        Cart cart = Cart.of(List.of(item("cornflakes", "2.52", 1)),
                List.of(new UnavailableItem("old-cereal", "Old Cereal", 3)));

        assertThat(cart.subtotal()).isEqualByComparingTo("2.52");
        assertThat(cart.unavailableItems()).extracting(UnavailableItem::product).containsExactly("old-cereal");
    }

    @Test
    void stockStatusMatchesCatalog() {
        assertThat(StockStatus.of(10, true, 5)).isEqualTo(StockStatus.IN_STOCK);
        assertThat(StockStatus.of(5, true, 5)).isEqualTo(StockStatus.LOW_STOCK);
        assertThat(StockStatus.of(0, true, 5)).isEqualTo(StockStatus.OUT_OF_STOCK);
        assertThat(StockStatus.of(10, false, 5)).isEqualTo(StockStatus.UNAVAILABLE);
    }

    private static CartItem item(String product, String price, int quantity) {
        return new CartItem(product, product, new BigDecimal(price), quantity, 100, StockStatus.IN_STOCK);
    }
}
