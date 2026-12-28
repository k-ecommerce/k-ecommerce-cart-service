package com.kecommerce.cart.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

public record CartItem(
        String productId,
        String productName,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal lineTotal,
        Instant addedAt) {

    public static CartItem create(String productId, String productName, BigDecimal unitPrice,
                                  int quantity, Instant addedAt) {
        BigDecimal normalizedPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
        BigDecimal lineTotal = normalizedPrice.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
        return new CartItem(productId, productName, normalizedPrice, quantity, lineTotal, addedAt);
    }
}
