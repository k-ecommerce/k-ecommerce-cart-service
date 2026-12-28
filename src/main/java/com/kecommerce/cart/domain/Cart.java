package com.kecommerce.cart.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

public record Cart(String userId, List<CartItem> items, BigDecimal totalAmount, Instant updatedAt) {

    public static Cart empty(String userId) {
        return new Cart(userId, List.of(), new BigDecimal("0.00"), null);
    }

    public static Cart of(String userId, List<CartItem> items, Instant updatedAt) {
        List<CartItem> copy = List.copyOf(items);
        BigDecimal total = copy.stream()
                .map(CartItem::lineTotal)
                .reduce(new BigDecimal("0.00"), BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new Cart(userId, copy, total, updatedAt);
    }
}
