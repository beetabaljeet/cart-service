package com.ecommerce.cartservice.messaging;

import com.ecommerce.cartservice.model.CartLine;
import com.ecommerce.cartservice.product.ProductCatalog;
import com.ecommerce.cartservice.product.ProductCopy;
import com.ecommerce.cartservice.service.CartService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ConsumersTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ProductCatalog catalog = mock(ProductCatalog.class);
    private final CartService cartService = mock(CartService.class);
    private final ItemUpdatedConsumer itemUpdated = new ItemUpdatedConsumer(catalog, objectMapper);
    private final OrderConfirmedConsumer orderConfirmed = new OrderConfirmedConsumer(cartService, objectMapper);

    @Test
    void itemUpdatedRefreshesTheLocalCopy() {
        itemUpdated.onItemUpdated(record("item.updated", "weetabix", """
                {"eventId":"e-1","eventType":"ItemUpdated","occurredAt":"2026-12-21T10:00:00Z",
                 "catalogItemId":"weetabix","title":"Weetabix","category":"cereal","price":9.98,
                 "availableQuantity":2,"active":true,"version":7}"""));

        verify(catalog).update(new ProductCopy("weetabix", "Weetabix", new BigDecimal("9.98"), 2, true, 7));
    }

    @Test
    void itemUpdatedWithoutPriceOrVersionGoesToTheDlt() {
        assertThatThrownBy(() -> itemUpdated.onItemUpdated(record("item.updated", "x",
                "{\"eventId\":\"e\",\"catalogItemId\":\"x\",\"price\":1.00}")))
                .isInstanceOf(InvalidEventException.class);
        assertThatThrownBy(() -> itemUpdated.onItemUpdated(record("item.updated", "x", "not json")))
                .isInstanceOf(InvalidEventException.class);
        verifyNoInteractions(catalog);
    }

    @Test
    void orderConfirmedRemovesTheBoughtLines() {
        orderConfirmed.onOrderConfirmed(record("order.confirmed", "6f1e", """
                {"eventId":"e-2","eventType":"OrderConfirmed","occurredAt":"2026-12-21T10:00:02Z",
                 "orderId":"6f1e0000-0000-0000-0000-000000000001","customerId":"cust-42",
                 "items":[{"catalogItemId":"cornflakes","quantity":2,"unitPrice":2.52},
                          {"catalogItemId":"weetabix","quantity":1,"unitPrice":9.98}]}"""));

        verify(cartService).removeBoughtItems("e-2", "cust-42",
                List.of(new CartLine("cornflakes", 2), new CartLine("weetabix", 1)));
    }

    @Test
    void orderConfirmedWithoutCustomerOrItemsGoesToTheDlt() {
        assertThatThrownBy(() -> orderConfirmed.onOrderConfirmed(record("order.confirmed", "k",
                "{\"eventId\":\"e\",\"items\":[]}"))).isInstanceOf(InvalidEventException.class);
        assertThatThrownBy(() -> orderConfirmed.onOrderConfirmed(record("order.confirmed", "k",
                "{\"eventId\":\"e\",\"customerId\":\"c\"}"))).isInstanceOf(InvalidEventException.class);
        assertThatThrownBy(() -> orderConfirmed.onOrderConfirmed(record("order.confirmed", "k",
                "{\"eventId\":\"e\",\"customerId\":\"c\",\"items\":[{\"catalogItemId\":\"x\",\"quantity\":0}]}")))
                .isInstanceOf(InvalidEventException.class);
        verify(cartService, org.mockito.Mockito.never()).removeBoughtItems(any(), any(), any());
    }

    private static ConsumerRecord<String, String> record(String topic, String key, String value) {
        return new ConsumerRecord<>(topic, 0, 0, key, value);
    }
}
