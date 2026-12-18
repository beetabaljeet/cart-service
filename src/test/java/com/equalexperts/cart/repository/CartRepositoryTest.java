package com.equalexperts.cart.repository;

import com.equalexperts.cart.model.CartItem;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** Runs against the real in-memory H2 database. */
@DataJpaTest
class CartRepositoryTest {

    @Autowired
    private CartRepository repository;

    private static CartItem item(String product, int quantity) {
        return new CartItem(product, product, new BigDecimal("2.52"), quantity);
    }

    @Test
    void savesAndFindsItemsByProduct() {
        repository.save(item("cornflakes", 1));

        assertThat(repository.findByProduct("cornflakes")).get()
                .extracting(CartItem::getProduct, CartItem::getUnitPrice, CartItem::getQuantity)
                .containsExactly("cornflakes", new BigDecimal("2.52"), 1);
        assertThat(repository.findByProduct("weetabix")).isEmpty();
    }

    @Test
    void updatingAQuantityKeepsTheItemsPlace() {
        repository.save(item("cornflakes", 1));
        repository.save(item("weetabix", 1));
        CartItem cornflakes = repository.findByProduct("cornflakes").orElseThrow();
        cornflakes.addQuantity(1);
        repository.save(cornflakes);

        assertThat(repository.findAllByOrderByIdAsc())
                .extracting(CartItem::getProduct, CartItem::getQuantity)
                .containsExactly(tuple("cornflakes", 2), tuple("weetabix", 1));
    }

    @Test
    void aProductCanOnlyBeInTheCartOnce() {
        repository.saveAndFlush(item("cornflakes", 1));

        assertThatThrownBy(() -> repository.saveAndFlush(item("cornflakes", 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deleteAllEmptiesTheCart() {
        repository.save(item("cornflakes", 1));

        repository.deleteAll();

        assertThat(repository.findAll()).isEmpty();
    }
}
