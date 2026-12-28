package com.kecommerce.cart.web.dto;

import java.math.BigDecimal;

public record CheckoutResponse(String checkoutId, String status, BigDecimal totalAmount, int itemCount) {
}
