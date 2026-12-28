package com.kecommerce.cart.web;

import com.kecommerce.cart.domain.Cart;
import com.kecommerce.cart.service.CartService;
import com.kecommerce.cart.web.dto.AddCartItemRequest;
import com.kecommerce.cart.web.dto.CheckoutResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private static final String USER_HEADER = "X-User-Id";
    private static final int MAX_USER_ID_LENGTH = 128;

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public Cart getCart(@RequestHeader(USER_HEADER) String userId) {
        return cartService.getCart(requireUserId(userId));
    }

    @PostMapping("/items")
    public Cart addItem(@RequestHeader(USER_HEADER) String userId,
                        @Valid @RequestBody AddCartItemRequest request) {
        return cartService.addItem(requireUserId(userId), request);
    }

    @DeleteMapping("/items/{productId}")
    public Cart removeItem(@RequestHeader(USER_HEADER) String userId,
                           @PathVariable String productId) {
        return cartService.removeItem(requireUserId(userId), productId);
    }

    @PostMapping("/checkout")
    public ResponseEntity<CheckoutResponse> checkout(@RequestHeader(USER_HEADER) String userId) {
        CheckoutResponse response = cartService.checkout(requireUserId(userId));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    private String requireUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, USER_HEADER + " header must not be blank");
        }
        String trimmed = userId.trim();
        if (trimmed.length() > MAX_USER_ID_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, USER_HEADER + " header must be at most " + MAX_USER_ID_LENGTH + " characters");
        }
        return trimmed;
    }
}
