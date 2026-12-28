package com.kecommerce.cart.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductSnapshot(String id, String name, BigDecimal price, Integer stockQuantity) {
}
