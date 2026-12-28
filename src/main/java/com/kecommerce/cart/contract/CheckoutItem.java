package com.kecommerce.cart.contract;

import java.math.BigDecimal;

public record CheckoutItem(
        String productId,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {
}
