package com.ordersaga.orderservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.slf4j.MDC;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class ProductClient {

    private final RestClient restClient;

    public ProductClient(RestClient.Builder builder,
                         @Value("${product-service.url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(1000);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Retry(name = "productClient", fallbackMethod = "getProductFallback")
    @CircuitBreaker(name = "productClient", fallbackMethod = "getProductFallback")
    public ProductInfo getProduct(UUID productId) {
        String correlationId = MDC.get("correlationId");
        return restClient.get()
                .uri("/products/{id}", productId)
                .headers(h -> { if (correlationId != null) h.set("X-Correlation-Id", correlationId); })
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new ProductNotFoundException(productId);
                })
                .body(ProductInfo.class);
    }

    ProductInfo getProductFallback(UUID productId, Throwable ex) {
        if (ex instanceof ProductNotFoundException pnfe) {
            throw pnfe;
        }
        throw new ProductUnavailableException(productId, ex);
    }

    public static class ProductUnavailableException extends RuntimeException {
        private final UUID productId;
        public ProductUnavailableException(UUID productId, Throwable cause) {
            super("product service unavailable for product " + productId, cause);
            this.productId = productId;
        }
        public UUID getProductId() { return productId; }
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
