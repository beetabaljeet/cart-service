package com.ecommerce.cartservice.messaging;

import com.ecommerce.cartservice.product.ProductCatalog;
import com.ecommerce.cartservice.product.ProductCopy;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Catalog's item.updated keeps the local copy of prices and stock fresh. It comes after every change to an item
 * (price, details, stock, a reservation or a release), keyed by item id. The copy keeps the highest version, so a
 * repeated or late event changes nothing; no list of handled event ids is needed.
 */
@Component
public class ItemUpdatedConsumer {

    private static final Logger log = LoggerFactory.getLogger(ItemUpdatedConsumer.class);

    private final ProductCatalog catalog;
    private final ObjectMapper objectMapper;

    public ItemUpdatedConsumer(ProductCatalog catalog, ObjectMapper objectMapper) {
        this.catalog = catalog;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.topics.item-updated:item.updated}", groupId = "${spring.kafka.consumer.group-id:cart-service}")
    public void onItemUpdated(ConsumerRecord<String, String> record) {
        JsonNode event = EventParser.parse(objectMapper, record);
        String id = EventParser.text(event, "catalogItemId", record);
        JsonNode price = event.get("price");
        JsonNode version = event.get("version");
        if (price == null || !price.isNumber() || version == null || !version.canConvertToLong()) {
            throw new InvalidEventException("item.updated for " + id + " has no price or version", null);
        }
        ProductCopy copy = new ProductCopy(id, event.path("title").asText(id), new BigDecimal(price.asText()),
                event.path("availableQuantity").asInt(0), event.path("active").asBoolean(true), version.asLong());
        if (catalog.update(copy)) {
            log.debug("Local copy of {} is now version {}", id, copy.version());
        }
    }
}
