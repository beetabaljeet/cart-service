package com.equalexperts.cart.service;

import com.equalexperts.cart.client.PriceApiClient;
import com.equalexperts.cart.client.Product;
import com.equalexperts.cart.client.ProductNotFoundException;
import com.equalexperts.cart.model.Cart;
import com.equalexperts.cart.model.CartItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The service with the real repository on in-memory H2 and a stubbed price API client. */
@DataJpaTest
@Import(CartService.class)
class CartServiceTest {

    @Autowired
    private CartService cartService;

    @MockitoBean
    private PriceApiClient priceApiClient;

    @BeforeEach
    void setUp() {
        when(priceApiClient.getProduct("cornflakes")).thenReturn(new Product("Corn Flakes", new BigDecimal("2.52")));
        when(priceApiClient.getProduct("weetabix")).thenReturn(new Product("Weetabix", new BigDecimal("9.98")));
    }

    @Test
    void readmeExample() {
        cartService.addItem("cornflakes", 1);
        cartService.addItem("cornflakes", 1);
        Cart cart = cartService.addItem("weetabix", 1);

        assertThat(cart.items())
                .extracting(CartItem::getProduct, CartItem::getTitle, CartItem::getUnitPrice, CartItem::getQuantity)
                .containsExactly(
                        tuple("cornflakes", "Corn Flakes", new BigDecimal("2.52"), 2),
                        tuple("weetabix", "Weetabix", new BigDecimal("9.98"), 1));
        assertThat(cart.subtotal()).isEqualTo(new BigDecimal("15.02"));
        assertThat(cart.tax()).isEqualTo(new BigDecimal("1.88"));
        assertThat(cart.total()).isEqualTo(new BigDecimal("16.90"));

        Cart reread = cartService.getCart();
        assertThat(reread.items()).hasSize(2);
        assertThat(reread.total()).isEqualTo(new BigDecimal("16.90"));
    }

    @Test
    void looksUpAProductsPriceOnlyWhenItIsFirstAdded() {
        cartService.addItem("cornflakes", 1);
        cartService.addItem("cornflakes", 2);

        assertThat(cartService.getCart().items()).singleElement()
                .extracting(CartItem::getQuantity).isEqualTo(3);
        verify(priceApiClient, times(1)).getProduct("cornflakes");
    }

    @Test
    void unknownProductIsNotAdded() {
        when(priceApiClient.getProduct("granola")).thenThrow(new ProductNotFoundException("granola"));

        assertThatThrownBy(() -> cartService.addItem("granola", 1)).isInstanceOf(ProductNotFoundException.class);
        assertThat(cartService.getCart().items()).isEmpty();
    }

    @Test
    void rejectsQuantityBelowOneWithoutCallingThePriceApi() {
        assertThatThrownBy(() -> cartService.addItem("cornflakes", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cartService.addItem("cornflakes", -1)).isInstanceOf(IllegalArgumentException.class);
        verify(priceApiClient, never()).getProduct(anyString());
    }

    @Test
    void clearEmptiesTheCart() {
        cartService.addItem("cornflakes", 1);

        cartService.clear();

        assertThat(cartService.getCart().items()).isEmpty();
        assertThat(cartService.getCart().total()).isEqualTo(new BigDecimal("0.00"));
    }
}
