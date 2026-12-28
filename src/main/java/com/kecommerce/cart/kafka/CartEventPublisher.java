package com.kecommerce.cart.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kecommerce.cart.contract.CheckoutPayload;
import com.kecommerce.cart.contract.EventEnvelope;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class CartEventPublisher {

    public static final String CART_CHECKED_OUT_TOPIC = "cart.checked-out";
    private static final long SEND_TIMEOUT_SECONDS = 5;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public CartEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishCheckedOut(CheckoutPayload payload, String correlationId) {
        EventEnvelope<CheckoutPayload> envelope = EventEnvelope.of(
                CART_CHECKED_OUT_TOPIC, correlationId, payload);
        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new EventPublishException("Could not serialize cart.checked-out event", ex);
        }
        try {
            kafkaTemplate.send(CART_CHECKED_OUT_TOPIC, payload.userId(), json)
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EventPublishException("Interrupted while publishing cart.checked-out event", ex);
        } catch (Exception ex) {
            throw new EventPublishException("Could not publish cart.checked-out event to Kafka", ex);
        }
    }
}
