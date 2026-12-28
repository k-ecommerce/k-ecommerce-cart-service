package com.kecommerce.cart.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kecommerce.cart.domain.Cart;
import com.kecommerce.cart.domain.CartItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private ObjectMapper objectMapper;
    private CartStore cartStore;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        cartStore = new CartStore(redisTemplate, objectMapper, 7);
    }

    @Test
    void savesCartUnderExpectedKeyWithSevenDayTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        Instant now = Instant.parse("2026-01-01T10:00:00Z");
        Cart cart = Cart.of("demo-user", List.of(
                CartItem.create("product-1", "Keyboard", new BigDecimal("100.00"), 2, now)), now);

        cartStore.save(cart);

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq("cart:demo-user"), jsonCaptor.capture(), eq(Duration.ofDays(7)));
        assertThat(jsonCaptor.getValue()).contains("\"userId\":\"demo-user\"");
        assertThat(jsonCaptor.getValue()).contains("\"totalAmount\":200.00");
    }

    @Test
    void findsStoredCart() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        Instant now = Instant.parse("2026-01-01T10:00:00Z");
        Cart cart = Cart.of("demo-user", List.of(
                CartItem.create("product-1", "Keyboard", new BigDecimal("100.00"), 2, now)), now);
        when(valueOperations.get("cart:demo-user")).thenReturn(objectMapper.writeValueAsString(cart));

        Optional<Cart> result = cartStore.find("demo-user");

        assertThat(result).isPresent();
        assertThat(result.get().items()).hasSize(1);
        assertThat(result.get().totalAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    void returnsEmptyWhenNoCartExists() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("cart:missing-user")).thenReturn(null);

        assertThat(cartStore.find("missing-user")).isEmpty();
    }

    @Test
    void deletesCartKey() {
        cartStore.delete("demo-user");

        verify(redisTemplate).delete("cart:demo-user");
    }

    @Test
    void exposesSevenDayTtl() {
        assertThat(cartStore.ttl()).isEqualTo(Duration.ofDays(7));
    }
}
