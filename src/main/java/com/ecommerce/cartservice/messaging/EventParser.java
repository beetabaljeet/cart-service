package com.ecommerce.cartservice.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/** Reads event JSON and its required fields. Anything missing is an {@link InvalidEventException} (straight to DLT). */
final class EventParser {

    private EventParser() {
    }

    static JsonNode parse(ObjectMapper objectMapper, ConsumerRecord<String, String> record) {
        try {
            JsonNode node = record.value() == null ? null : objectMapper.readTree(record.value());
            if (node == null || !node.isObject()) {
                throw new InvalidEventException("Event on " + record.topic() + " is not a JSON object", null);
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new InvalidEventException("Event on " + record.topic() + " is not valid JSON", e);
        }
    }

    static String text(JsonNode event, String field, ConsumerRecord<String, String> record) {
        JsonNode value = event.get(field);
        if (value == null || value.isNull() || value.asText().isBlank()) {
            throw new InvalidEventException("Event on " + record.topic() + " has no " + field, null);
        }
        return value.asText();
    }
}
