package com.kecommerce.cart.service;

public class EmptyCartException extends RuntimeException {

    public EmptyCartException(String userId) {
        super("Cart is empty for user: " + userId);
    }
}
