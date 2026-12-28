package com.kecommerce.cart.client;

import com.kecommerce.cart.service.ProductNotFoundException;
import com.kecommerce.cart.service.ProductServiceUnavailableException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ProductClient {

    private final RestClient productsRestClient;

    public ProductClient(@Qualifier("productsRestClient") RestClient productsRestClient) {
        this.productsRestClient = productsRestClient;
    }

    public ProductSnapshot getProduct(String productId) {
        try {
            ProductSnapshot product = productsRestClient.get()
                    .uri("/api/products/{id}", productId)
                    .retrieve()
                    .body(ProductSnapshot.class);
            if (product == null || product.id() == null || product.name() == null || product.price() == null) {
                throw new ProductNotFoundException(productId);
            }
            return product;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().is4xxClientError()) {
                throw new ProductNotFoundException(productId, ex);
            }
            throw new ProductServiceUnavailableException(
                    "Products service responded with HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new ProductServiceUnavailableException("Products service is unreachable", ex);
        }
    }
}
