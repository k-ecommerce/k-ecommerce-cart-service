package com.kecommerce.cart.service;

import com.kecommerce.cart.client.ProductClient;
import com.kecommerce.cart.client.ProductSnapshot;
import com.kecommerce.cart.contract.CheckoutPayload;
import com.kecommerce.cart.domain.Cart;
import com.kecommerce.cart.domain.CartItem;
import com.kecommerce.cart.kafka.CartEventPublisher;
import com.kecommerce.cart.store.CartStore;
import com.kecommerce.cart.web.dto.AddCartItemRequest;
import com.kecommerce.cart.web.dto.CheckoutResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    private static final String USER_ID = "user-1";
    private static final String PRODUCT_ID = "11111111-1111-1111-1111-111111111111";

    @Mock
    private CartStore cartStore;

    @Mock
    private ProductClient productClient;

    @Mock
    private CartEventPublisher eventPublisher;

    private CartService cartService;

    @BeforeEach
    void setUp() {
        cartService = new CartService(cartStore, productClient, eventPublisher);
    }

    @Test
    void addItemFetchesProductAndStoresCartWithCurrentPrice() {
        when(productClient.getProduct(PRODUCT_ID))
                .thenReturn(new ProductSnapshot(PRODUCT_ID, "Mechanical Keyboard", new BigDecimal("1299.90"), 25));
        when(cartStore.find(USER_ID)).thenReturn(Optional.empty());

        Cart cart = cartService.addItem(USER_ID, new AddCartItemRequest(PRODUCT_ID, 2));

        assertThat(cart.userId()).isEqualTo(USER_ID);
        assertThat(cart.items()).hasSize(1);
        CartItem item = cart.items().getFirst();
        assertThat(item.productName()).isEqualTo("Mechanical Keyboard");
        assertThat(item.unitPrice()).isEqualByComparingTo("1299.90");
        assertThat(item.quantity()).isEqualTo(2);
        assertThat(item.lineTotal()).isEqualByComparingTo("2599.80");
        assertThat(cart.totalAmount()).isEqualByComparingTo("2599.80");

        ArgumentCaptor<Cart> saved = ArgumentCaptor.forClass(Cart.class);
        verify(cartStore).save(saved.capture());
        assertThat(saved.getValue().totalAmount()).isEqualByComparingTo("2599.80");
        verify(productClient).getProduct(PRODUCT_ID);
    }

    @Test
    void addItemIncrementsQuantityAndRefreshesUnitPriceForExistingProduct() {
        Instant addedAt = Instant.parse("2026-01-01T10:00:00Z");
        Cart existing = Cart.of(USER_ID, List.of(
                CartItem.create(PRODUCT_ID, "Mechanical Keyboard", new BigDecimal("1199.90"), 2, addedAt)), addedAt);
        when(cartStore.find(USER_ID)).thenReturn(Optional.of(existing));
        when(productClient.getProduct(PRODUCT_ID))
                .thenReturn(new ProductSnapshot(PRODUCT_ID, "Mechanical Keyboard", new BigDecimal("1299.90"), 25));

        Cart cart = cartService.addItem(USER_ID, new AddCartItemRequest(PRODUCT_ID, 1));

        assertThat(cart.items()).hasSize(1);
        CartItem item = cart.items().getFirst();
        assertThat(item.quantity()).isEqualTo(3);
        assertThat(item.unitPrice()).isEqualByComparingTo("1299.90");
        assertThat(item.lineTotal()).isEqualByComparingTo("3899.70");
        assertThat(item.addedAt()).isEqualTo(addedAt);
        assertThat(cart.totalAmount()).isEqualByComparingTo("3899.70");
    }

    @Test
    void removeItemRemovesOnlyMatchingProduct() {
        Instant now = Instant.parse("2026-01-01T10:00:00Z");
        Cart existing = Cart.of(USER_ID, List.of(
                CartItem.create(PRODUCT_ID, "Keyboard", new BigDecimal("100.00"), 1, now),
                CartItem.create("22222222-2222-2222-2222-222222222222", "Mouse", new BigDecimal("50.00"), 2, now)), now);
        when(cartStore.find(USER_ID)).thenReturn(Optional.of(existing));

        Cart cart = cartService.removeItem(USER_ID, PRODUCT_ID);

        assertThat(cart.items()).hasSize(1);
        assertThat(cart.items().getFirst().productId()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(cart.totalAmount()).isEqualByComparingTo("100.00");
        verify(cartStore).save(any(Cart.class));
    }

    @Test
    void checkoutPublishesCartCheckedOutEventAndKeepsCartUntilOrderCompletes() {
        Instant now = Instant.parse("2026-01-01T10:00:00Z");
        Cart existing = Cart.of(USER_ID, List.of(
                CartItem.create(PRODUCT_ID, "Keyboard", new BigDecimal("1299.90"), 2, now)), now);
        when(cartStore.find(USER_ID)).thenReturn(Optional.of(existing));

        CheckoutResponse response = cartService.checkout(USER_ID);

        assertThat(response.checkoutId()).isNotBlank();
        assertThat(response.status()).isEqualTo("CHECKED_OUT");
        assertThat(response.totalAmount()).isEqualByComparingTo("2599.80");
        assertThat(response.itemCount()).isEqualTo(1);

        ArgumentCaptor<CheckoutPayload> payloadCaptor = ArgumentCaptor.forClass(CheckoutPayload.class);
        ArgumentCaptor<String> correlationCaptor = ArgumentCaptor.forClass(String.class);
        verify(eventPublisher).publishCheckedOut(payloadCaptor.capture(), correlationCaptor.capture());

        CheckoutPayload payload = payloadCaptor.getValue();
        assertThat(payload.checkoutId()).isEqualTo(response.checkoutId());
        assertThat(correlationCaptor.getValue()).isEqualTo(response.checkoutId());
        assertThat(payload.userId()).isEqualTo(USER_ID);
        assertThat(payload.totalAmount()).isEqualByComparingTo("2599.80");
        assertThat(payload.items()).hasSize(1);
        assertThat(payload.items().getFirst().productId()).isEqualTo(PRODUCT_ID);
        assertThat(payload.items().getFirst().quantity()).isEqualTo(2);
        assertThat(payload.items().getFirst().unitPrice()).isEqualByComparingTo("1299.90");

        verify(cartStore, never()).delete(any());
        verify(cartStore, never()).save(any());
    }

    @Test
    void checkoutRejectsEmptyCart() {
        when(cartStore.find(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.checkout(USER_ID))
                .isInstanceOf(EmptyCartException.class);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void getCartReturnsEmptyCartWhenNothingStored() {
        when(cartStore.find(eq(USER_ID))).thenReturn(Optional.empty());

        Cart cart = cartService.getCart(USER_ID);

        assertThat(cart.items()).isEmpty();
        assertThat(cart.totalAmount()).isEqualByComparingTo("0.00");
        assertThat(cart.updatedAt()).isNull();
    }
}
