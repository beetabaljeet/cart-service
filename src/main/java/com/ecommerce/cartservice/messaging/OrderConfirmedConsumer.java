package com.ecommerce.cartservice.messaging;

import com.ecommerce.cartservice.model.CartLine;
import com.ecommerce.cartservice.service.CartService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Order service's order.confirmed: catalog reserved the stock, so the bought items leave the customer's cart
 * (cart:user:{customerId}). Applied once per eventId, as delivery is at least once.
 */
@Component
public class OrderConfirmedConsumer {

    private final CartService cartService;
    private final ObjectMapper objectMapper;

    public OrderConfirmedConsumer(CartService cartService, ObjectMapper objectMapper) {
        this.cartService = cartService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.topics.order-confirmed:order.confirmed}", groupId = "${spring.kafka.consumer.group-id:cart-service}")
    public void onOrderConfirmed(ConsumerRecord<String, String> record) {
        JsonNode event = EventParser.parse(objectMapper, record);
        String eventId = EventParser.text(event, "eventId", record);
        String customerId = EventParser.text(event, "customerId", record);
        JsonNode items = event.get("items");
        if (items == null || !items.isArray()) {
            throw new InvalidEventException("order.confirmed has no items array", null);
        }
        List<CartLine> bought = new ArrayList<>();
        for (JsonNode item : items) {
            String id = item.path("catalogItemId").asText("");
            int quantity = item.path("quantity").asInt(0);
            if (id.isBlank() || quantity < 1) {
                throw new InvalidEventException("order.confirmed has a line without an item id or quantity", null);
            }
            bought.add(new CartLine(id, quantity));
        }
        cartService.removeBoughtItems(eventId, customerId, bought);
    }
}
