package com.kecommerce.cart.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kecommerce.cart.contract.EventEnvelope;
import com.kecommerce.cart.contract.OrderCompletedPayload;
import com.kecommerce.cart.store.CartStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CartEventConsumer {

    public static final String ORDER_COMPLETED_TOPIC = "order.completed";
    private static final Logger log = LoggerFactory.getLogger(CartEventConsumer.class);

    private final CartStore cartStore;
    private final ObjectMapper objectMapper;

    public CartEventConsumer(CartStore cartStore, ObjectMapper objectMapper) {
        this.cartStore = cartStore;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = ORDER_COMPLETED_TOPIC, groupId = "${spring.kafka.consumer.group-id}")
    public void onOrderCompleted(String message) {
        EventEnvelope<JsonNode> envelope;
        try {
            envelope = objectMapper.readValue(message, new TypeReference<EventEnvelope<JsonNode>>() {
            });
        } catch (JsonProcessingException ex) {
            log.error("Ignoring malformed Kafka message on topic {}: {}", ORDER_COMPLETED_TOPIC, message, ex);
            return;
        }

        if (!ORDER_COMPLETED_TOPIC.equals(envelope.eventType())) {
            log.warn("Ignoring unexpected eventType '{}' on topic {}", envelope.eventType(), ORDER_COMPLETED_TOPIC);
            return;
        }

        OrderCompletedPayload payload;
        try {
            payload = objectMapper.treeToValue(envelope.payload(), OrderCompletedPayload.class);
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            log.error("Ignoring order.completed event with invalid payload, eventId={}", envelope.eventId(), ex);
            return;
        }

        if (payload == null || payload.userId() == null || payload.userId().isBlank()) {
            log.warn("Ignoring order.completed event without userId, eventId={}", envelope.eventId());
            return;
        }

        cartStore.delete(payload.userId());
        log.info("Cleared cart for user {} after order {} completed (eventId={})",
                payload.userId(), payload.orderId(), envelope.eventId());
    }
}
