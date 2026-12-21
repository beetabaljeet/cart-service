package com.ecommerce.cartservice.product;

import com.ecommerce.cartservice.TestData;
import com.ecommerce.cartservice.config.AppProperties;
import com.ecommerce.cartservice.exception.CatalogUnavailableException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductCatalogTest {

    private final ProductCopyRepository copies = mock(ProductCopyRepository.class);
    private final CatalogClient client = mock(CatalogClient.class);
    private final ProductCatalog catalog = new ProductCatalog(copies, client, new AppProperties(
            new AppProperties.Cart(Duration.ofDays(7), Duration.ofDays(30), 99, 50, 5),
            new AppProperties.GuestCookie("guestId", true, "Lax"),
            new AppProperties.Catalog("http://catalog", Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofMinutes(10)),
            new AppProperties.Events(Duration.ofDays(7)),
            new AppProperties.Topics("item.updated", "order.confirmed")));

    @Test
    void localCopyIsUsedWithoutCallingCatalog() {
        when(copies.findAll(List.of("cornflakes"))).thenReturn(new HashMap<>(Map.of("cornflakes", TestData.cornflakes())));

        assertThat(catalog.findAll(List.of("cornflakes"))).containsKey("cornflakes");
        verify(client, never()).getProduct(anyString());
    }

    @Test
    void missingCopyIsReadFromCatalogAndKeptForAWhile() {
        ProductCopy fromCatalog = new ProductCopy("weetabix", "Weetabix", TestData.weetabix().price(), 3, true,
                ProductCopy.FROM_CATALOG_READ);
        when(copies.findAll(List.of("cornflakes", "weetabix")))
                .thenReturn(new HashMap<>(Map.of("cornflakes", TestData.cornflakes())));
        when(client.getProduct("weetabix")).thenReturn(Optional.of(fromCatalog));

        Map<String, ProductCopy> found = catalog.findAll(List.of("cornflakes", "weetabix"));

        assertThat(found).containsOnlyKeys("cornflakes", "weetabix");
        verify(copies).saveFallback(fromCatalog, Duration.ofMinutes(10));
    }

    @Test
    void itemsCatalogDoesNotKnowAreLeftOut() {
        when(copies.findAll(List.of("nope"))).thenReturn(new HashMap<>());
        when(client.getProduct("nope")).thenReturn(Optional.empty());

        assertThat(catalog.findAll(List.of("nope"))).isEmpty();
    }

    @Test
    void catalogBeingDownIsReported() {
        when(copies.findAll(List.of("nope"))).thenReturn(new HashMap<>());
        when(client.getProduct("nope")).thenThrow(new CatalogUnavailableException("down", null));

        assertThatThrownBy(() -> catalog.findAll(List.of("nope"))).isInstanceOf(CatalogUnavailableException.class);
    }
}
