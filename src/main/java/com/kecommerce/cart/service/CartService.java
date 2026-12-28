package com.kecommerce.cart.service;

import com.kecommerce.cart.client.ProductClient;
import com.kecommerce.cart.client.ProductSnapshot;
import com.kecommerce.cart.contract.CheckoutItem;
import com.kecommerce.cart.contract.CheckoutPayload;
import com.kecommerce.cart.domain.Cart;
import com.kecommerce.cart.domain.CartItem;
import com.kecommerce.cart.kafka.CartEventPublisher;
import com.kecommerce.cart.store.CartStore;
import com.kecommerce.cart.web.dto.AddCartItemRequest;
import com.kecommerce.cart.web.dto.CheckoutResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);

    private final CartStore cartStore;
    private final ProductClient productClient;
    private final CartEventPublisher eventPublisher;

    public CartService(CartStore cartStore, ProductClient productClient, CartEventPublisher eventPublisher) {
        this.cartStore = cartStore;
        this.productClient = productClient;
        this.eventPublisher = eventPublisher;
    }

    public Cart getCart(String userId) {
        return cartStore.find(userId).orElseGet(() -> Cart.empty(userId));
    }

    public Cart addItem(String userId, AddCartItemRequest request) {
        String requestedProductId = request.productId().trim();
        // Synchronous REST call: validates existence and fetches the current price/name.
        ProductSnapshot product = productClient.getProduct(requestedProductId);

        Cart cart = getCart(userId);
        List<CartItem> items = new ArrayList<>(cart.items());
        Instant now = Instant.now();

        int existingIndex = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).productId().equals(product.id())) {
                existingIndex = i;
                break;
            }
        }

        if (existingIndex >= 0) {
            CartItem existing = items.get(existingIndex);
            int newQuantity = Math.addExact(existing.quantity(), request.quantity());
            items.set(existingIndex, CartItem.create(
                    product.id(), product.name(), product.price(), newQuantity, existing.addedAt()));
        } else {
            items.add(CartItem.create(
                    product.id(), product.name(), product.price(), request.quantity(), now));
        }

        Cart updated = Cart.of(userId, items, now);
        cartStore.save(updated);
        log.info("Added {} x product {} to cart {}", request.quantity(), product.id(), userId);
        return updated;
    }

    public Cart removeItem(String userId, String productId) {
        String normalizedProductId = productId.trim();
        Cart cart = getCart(userId);
        List<CartItem> remaining = cart.items().stream()
                .filter(item -> !item.productId().equals(normalizedProductId))
                .toList();
        if (remaining.size() == cart.items().size()) {
            return cart;
        }
        Cart updated = Cart.of(userId, remaining, Instant.now());
        cartStore.save(updated);
        log.info("Removed product {} from cart {}", normalizedProductId, userId);
        return updated;
    }

    public CheckoutResponse checkout(String userId) {
        Cart cart = getCart(userId);
        if (cart.items().isEmpty()) {
            throw new EmptyCartException(userId);
        }

        String checkoutId = UUID.randomUUID().toString();
        List<CheckoutItem> items = cart.items().stream()
                .map(item -> new CheckoutItem(
                        item.productId(),
                        item.productName(),
                        item.quantity(),
                        item.unitPrice(),
                        item.lineTotal()))
                .toList();
        CheckoutPayload payload = new CheckoutPayload(checkoutId, userId, items, cart.totalAmount());
        eventPublisher.publishCheckedOut(payload, checkoutId);

        log.info("Checkout {} emitted for user {} with total {}", checkoutId, userId, cart.totalAmount());
        return new CheckoutResponse(checkoutId, "CHECKED_OUT", cart.totalAmount(), items.size());
    }
}
