package com.kecommerce.cart.contract;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderCompletedPayload(
        UUID orderId,
        UUID checkoutId,
        String userId,
        UUID paymentId,
        BigDecimal totalAmount) {
}
