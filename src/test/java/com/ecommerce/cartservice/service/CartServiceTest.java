package com.ecommerce.cartservice.service;

import com.ecommerce.cartservice.TestData;
import com.ecommerce.cartservice.config.AppProperties;
import com.ecommerce.cartservice.exception.CartLimitException;
import com.ecommerce.cartservice.exception.NotEnoughStockException;
import com.ecommerce.cartservice.exception.ProductNotFoundException;
import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.model.Cart;
import com.ecommerce.cartservice.model.CartLine;
import com.ecommerce.cartservice.model.StockStatus;
import com.ecommerce.cartservice.product.ProductCatalog;
import com.ecommerce.cartservice.product.ProductCopy;
import com.ecommerce.cartservice.repository.CartRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CartServiceTest {

    private static final CartOwner GUEST = CartOwner.guest("7a1d2c3e-0000-4000-8000-000000000001");
    private static final CartOwner USER = CartOwner.user("cust-42");

    private final CartRepository carts = mock(CartRepository.class);
    private final ProductCatalog catalog = mock(ProductCatalog.class);
    private final AppProperties properties = new AppProperties(
            new AppProperties.Cart(Duration.ofDays(7), Duration.ofDays(30), 99, 50, 5),
            new AppProperties.GuestCookie("guestId", true, "Lax"),
            new AppProperties.Catalog("http://catalog", Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofMinutes(10)),
            new AppProperties.Events(Duration.ofDays(7)),
            new AppProperties.Topics("item.updated", "order.confirmed"));
    private CartService service;

    @BeforeEach
    void setUp() {
        service = new CartService(carts, catalog, properties);
        when(catalog.find("cornflakes")).thenReturn(Optional.of(TestData.cornflakes()));
        when(catalog.find("weetabix")).thenReturn(Optional.of(TestData.weetabix()));
    }

    @Test
    void cartIsPricedFromTheLocalCopyOfCatalog() {
        when(carts.findLines(USER)).thenReturn(List.of(new CartLine("cornflakes", 2), new CartLine("weetabix", 1)));
        when(catalog.findAll(List.of("cornflakes", "weetabix")))
                .thenReturn(Map.of("cornflakes", TestData.cornflakes(), "weetabix", TestData.weetabix()));

        Cart cart = service.getCart(USER);

        assertThat(cart.items()).extracting(i -> i.product() + " " + i.title() + " " + i.unitPrice() + " x" + i.quantity())
                .containsExactly("cornflakes Corn Flakes 2.52 x2", "weetabix Weetabix 9.98 x1");
        assertThat(cart.subtotal()).isEqualByComparingTo("15.02");
        assertThat(cart.tax()).isEqualByComparingTo("1.88");
        assertThat(cart.total()).isEqualByComparingTo("16.90");
    }

    @Test
    void itemsCatalogNoLongerSellsAreShownApartAndLeftOutOfTotals() {
        ProductCopy retired = new ProductCopy("frosties", "Frosties", new BigDecimal("4.99"), 0, false, 4);
        when(carts.findLines(USER)).thenReturn(List.of(new CartLine("frosties", 1), new CartLine("cornflakes", 1),
                new CartLine("gone", 2)));
        when(catalog.findAll(anyList())).thenReturn(Map.of("frosties", retired, "cornflakes", TestData.cornflakes()));

        Cart cart = service.getCart(USER);

        assertThat(cart.items()).extracting(i -> i.product()).containsExactly("cornflakes");
        assertThat(cart.unavailableItems()).extracting(i -> i.product()).containsExactly("frosties", "gone");
        assertThat(cart.total()).isEqualByComparingTo("2.84");
    }

    @Test
    void lowStockIsShownOnTheLine() {
        when(carts.findLines(USER)).thenReturn(List.of(new CartLine("weetabix", 1)));
        when(catalog.findAll(anyList())).thenReturn(Map.of("weetabix", TestData.product("weetabix", "Weetabix", "9.98", 3)));

        assertThat(service.getCart(USER).items().get(0).stockStatus()).isEqualTo(StockStatus.LOW_STOCK);
    }

    @Test
    void emptyCartDoesNotAskCatalog() {
        when(carts.findLines(GUEST)).thenReturn(List.of());

        assertThat(service.getCart(GUEST).items()).isEmpty();
        verify(catalog, never()).findAll(anyList());
    }

    @Test
    void addUsesTheGuestExpiryForGuestCarts() {
        when(carts.add(eq(GUEST), eq("cornflakes"), eq(2), any())).thenReturn(2L);

        service.addItem(GUEST, "cornflakes", 2);

        verify(carts).add(GUEST, "cornflakes", 2, new CartRepository.Limits(99, 50, Duration.ofDays(7)));
    }

    @Test
    void addUsesTheCustomerExpiryForCustomerCarts() {
        when(carts.add(eq(USER), eq("cornflakes"), eq(1), any())).thenReturn(1L);

        service.addItem(USER, "cornflakes", 1);

        verify(carts).add(USER, "cornflakes", 1, new CartRepository.Limits(99, 50, Duration.ofDays(30)));
    }

    @Test
    void unknownOrRetiredItemsCantBeAdded() {
        when(catalog.find("nope")).thenReturn(Optional.empty());
        when(catalog.find("frosties")).thenReturn(Optional.of(
                new ProductCopy("frosties", "Frosties", new BigDecimal("4.99"), 10, false, 2)));

        assertThatThrownBy(() -> service.addItem(USER, "nope", 1)).isInstanceOf(ProductNotFoundException.class);
        assertThatThrownBy(() -> service.addItem(USER, "frosties", 1)).isInstanceOf(ProductNotFoundException.class);
        verify(carts, never()).add(any(), any(), anyInt(), any());
    }

    @Test
    void addingMoreThanCatalogHasIsRefused() {
        when(catalog.find("weetabix")).thenReturn(Optional.of(TestData.product("weetabix", "Weetabix", "9.98", 3)));
        when(carts.quantityOf(USER, "weetabix")).thenReturn(2);

        assertThatThrownBy(() -> service.addItem(USER, "weetabix", 2))
                .isInstanceOf(NotEnoughStockException.class)
                .hasMessage("weetabix has only 3 left, 4 asked for");
        verify(carts, never()).add(any(), any(), anyInt(), any());
    }

    @Test
    void outOfStockItemsCantBeAdded() {
        when(catalog.find("weetabix")).thenReturn(Optional.of(TestData.product("weetabix", "Weetabix", "9.98", 0)));

        assertThatThrownBy(() -> service.addItem(GUEST, "weetabix", 1)).hasMessage("weetabix is out of stock");
    }

    @Test
    void limitsFromRedisBecomeClearErrors() {
        when(carts.add(eq(USER), eq("cornflakes"), anyInt(), any()))
                .thenReturn(CartRepository.OVER_ITEM_LIMIT, CartRepository.OVER_LINE_LIMIT);

        assertThatThrownBy(() -> service.addItem(USER, "cornflakes", 1))
                .isInstanceOf(CartLimitException.class).hasMessageContaining("at most 99 of cornflakes");
        assertThatThrownBy(() -> service.addItem(USER, "cornflakes", 1))
                .isInstanceOf(CartLimitException.class).hasMessageContaining("at most 50 different items");
    }

    @Test
    void quantityMustBePositiveToAdd() {
        assertThatThrownBy(() -> service.addItem(USER, "cornflakes", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void settingZeroRemovesWithoutAStockCheck() {
        when(carts.setQuantity(eq(USER), eq("gone"), eq(0), any())).thenReturn(0L);

        service.setQuantity(USER, "gone", 0);

        verify(carts).setQuantity(eq(USER), eq("gone"), eq(0), any());
        verify(catalog, never()).find("gone");
    }

    @Test
    void settingAQuantityChecksTheNewQuantityAgainstStock() {
        when(catalog.find("weetabix")).thenReturn(Optional.of(TestData.product("weetabix", "Weetabix", "9.98", 3)));

        assertThatThrownBy(() -> service.setQuantity(USER, "weetabix", 4)).isInstanceOf(NotEnoughStockException.class);
    }

    @Test
    void mergeMovesTheGuestCartIntoTheCustomersCart() {
        service.merge("cust-42", GUEST.id());

        verify(carts).merge(GUEST, USER, new CartRepository.Limits(99, 50, Duration.ofDays(30)));
    }

    @Test
    void mergeWithoutAGuestCartOnlyReadsTheCustomersCart() {
        service.merge("cust-42", null);

        verify(carts, never()).merge(any(), any(), any());
        verify(carts).findLines(USER);
    }

    @Test
    void orderConfirmedRemovesBoughtItemsFromTheCustomersCart() {
        List<CartLine> bought = List.of(new CartLine("cornflakes", 2));
        when(carts.removeBought(USER, "evt-1", bought, Duration.ofDays(7))).thenReturn(true, false);

        assertThat(service.removeBoughtItems("evt-1", "cust-42", bought)).isTrue();
        assertThat(service.removeBoughtItems("evt-1", "cust-42", bought)).isFalse();
    }
}
