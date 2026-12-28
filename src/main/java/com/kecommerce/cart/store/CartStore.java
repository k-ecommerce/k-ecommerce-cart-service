package com.kecommerce.cart.store;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kecommerce.cart.domain.Cart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
public class CartStore {

    public static final String KEY_PREFIX = "cart:";
    private static final Logger log = LoggerFactory.getLogger(CartStore.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public CartStore(StringRedisTemplate redisTemplate,
                     ObjectMapper objectMapper,
                     @Value("${cart.ttl-days:7}") long ttlDays) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofDays(ttlDays);
    }

    public Optional<Cart> find(String userId) {
        String key = key(userId);
        String json = redisTemplate.opsForValue().get(key);
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, Cart.class));
        } catch (JsonProcessingException ex) {
            log.warn("Discarding unreadable cart data at key {}", key, ex);
            redisTemplate.delete(key);
            return Optional.empty();
        }
    }

    public void save(Cart cart) {
        String key = key(cart.userId());
        try {
            String json = objectMapper.writeValueAsString(cart);
            redisTemplate.opsForValue().set(key, json, ttl);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize cart for user " + cart.userId(), ex);
        }
    }

    public void delete(String userId) {
        redisTemplate.delete(key(userId));
    }

    public static String key(String userId) {
        return KEY_PREFIX + userId;
    }

    public Duration ttl() {
        return ttl;
    }
}
