package com.ordersaga.orderservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class ProductClient {

    private final RestClient restClient;

    public ProductClient(RestClient.Builder builder,
                         @Value("${product-service.url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public ProductInfo getProduct(UUID productId) {
        return restClient.get()
                .uri("/products/{id}", productId)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new ProductNotFoundException(productId);
                })
                .body(ProductInfo.class);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProductInfo(UUID id, String name, BigDecimal price) {
    }

    public static class ProductNotFoundException extends RuntimeException {
        public ProductNotFoundException(UUID productId) {
            super("product not found: " + productId);
        }
    }
}