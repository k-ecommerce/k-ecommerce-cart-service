package com.kecommerce.cart.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kecommerce.cart.contract.EventEnvelope;
import com.kecommerce.cart.contract.OrderCompletedPayload;
import com.kecommerce.cart.store.CartStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class CartEventConsumerTest {

    @Mock
    private CartStore cartStore;

    private ObjectMapper objectMapper;
    private CartEventConsumer consumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        consumer = new CartEventConsumer(cartStore, objectMapper);
    }

    @Test
    void orderCompletedEventClearsUsersCart() throws Exception {
        OrderCompletedPayload payload = new OrderCompletedPayload(
                UUID.randomUUID(), UUID.randomUUID(), "user-42", UUID.randomUUID(), new BigDecimal("100.00"));
        EventEnvelope<OrderCompletedPayload> envelope = EventEnvelope.of(
                "order.completed", payload.checkoutId().toString(), payload);

        consumer.onOrderCompleted(objectMapper.writeValueAsString(envelope));

        verify(cartStore).delete("user-42");
    }

    @Test
    void ignoresUnexpectedEventType() throws Exception {
        EventEnvelope<OrderCompletedPayload> envelope = EventEnvelope.of(
                "order.cancelled", UUID.randomUUID().toString(),
                new OrderCompletedPayload(UUID.randomUUID(), UUID.randomUUID(), "user-42", UUID.randomUUID(),
                        new BigDecimal("100.00")));

        consumer.onOrderCompleted(objectMapper.writeValueAsString(envelope));

        verifyNoInteractions(cartStore);
    }

    @Test
    void ignoresMalformedMessageWithoutThrowing() {
        consumer.onOrderCompleted("not-json");

        verifyNoInteractions(cartStore);
    }
}
