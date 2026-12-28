package com.kecommerce.cart.contract;

import java.math.BigDecimal;
import java.util.List;

public record CheckoutPayload(
        String checkoutId,
        String userId,
        List<CheckoutItem> items,
        BigDecimal totalAmount) {
}
