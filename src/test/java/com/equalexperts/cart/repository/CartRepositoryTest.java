package com.equalexperts.cart.repository;

import com.equalexperts.cart.model.CartItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CartRepositoryTest {

    private final CartRepository repository = new CartRepository();

    private static CartItem item(String product, int quantity) {
        return new CartItem(product, product, new BigDecimal("1.00"), quantity);
    }

    @Test
    void savesAndFindsItemsByProduct() {
        repository.save(item("cornflakes", 1));

        assertThat(repository.findByProduct("cornflakes")).contains(item("cornflakes", 1));
        assertThat(repository.findByProduct("weetabix")).isEmpty();
    }

    @Test
    void savingTheSameProductReplacesItAndKeepsItsPlace() {
        repository.save(item("cornflakes", 1));
        repository.save(item("weetabix", 1));
        repository.save(item("cornflakes", 2));

        assertThat(repository.findAll()).containsExactly(item("cornflakes", 2), item("weetabix", 1));
    }

    @Test
    void deleteAllEmptiesTheCart() {
        repository.save(item("cornflakes", 1));

        repository.deleteAll();

        assertThat(repository.findAll()).isEmpty();
    }
}
