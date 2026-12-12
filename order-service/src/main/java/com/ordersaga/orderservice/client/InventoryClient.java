package com.ordersaga.orderservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
public class InventoryClient {

    private static final Logger log = LoggerFactory.getLogger(InventoryClient.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public InventoryClient(RestClient.Builder builder,
                           ObjectMapper objectMapper,
                           @Value("${inventory-service.url}") String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(2000);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(factory).build();
        this.objectMapper = objectMapper;
    }

    @Retry(name = "inventoryClient", fallbackMethod = "reserveFallback")
    @CircuitBreaker(name = "inventoryClient", fallbackMethod = "reserveFallback")
    public ReserveResult reserve(UUID orderId, List<Item> items, UUID correlationId) {
        ReserveBatchResponse response = restClient.post()
                .uri("/inventory/reserves")
                .header("X-Correlation-Id", correlationId.toString())
                .body(new ReserveBatchRequest(orderId, items))
                .retrieve()
                .onStatus(status -> status.value() == 409, (req, res) -> {
                    throw parseConflict(orderId, res.getBody());
                })
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new PartialReserveException(orderId, List.of());
                })
                .body(ReserveBatchResponse.class);
        return new ReserveResult(response.orderId(), response.reserveIds());
    }

    private PartialReserveException parseConflict(UUID orderId, java.io.InputStream body) {
        try {
            byte[] bytes = body.readAllBytes();
            if (bytes.length == 0) {
                return new PartialReserveException(orderId, List.of());
            }
            ConflictBody conflict = objectMapper.readValue(bytes, ConflictBody.class);
            List<UUID> ids = conflict.reservedItems() == null
                    ? List.of()
                    : conflict.reservedItems().stream()
                        .map(ConflictBody.ReservedItem::reserveId)
                        .toList();
            return new PartialReserveException(orderId, ids);
        } catch (IOException ex) {
            log.warn("cannot parse 409 conflict body for order {}, using empty reserveIds", orderId, ex);
            return new PartialReserveException(orderId, List.of());
        }
    }

    ReserveResult reserveFallback(UUID orderId, List<Item> items, UUID correlationId, Throwable ex) {
        if (ex instanceof PartialReserveException pre) {
            throw pre;
        }
        throw new InventoryUnavailableException(orderId, ex);
    }

    public static class InventoryUnavailableException extends RuntimeException {
        private final UUID orderId;
        public InventoryUnavailableException(UUID orderId, Throwable cause) {
            super("inventory unavailable for order " + orderId, cause);
            this.orderId = orderId;
        }
        public UUID getOrderId() { return orderId; }
    }

    public record Item(UUID productId, int qty) {}

    private record ReserveBatchRequest(UUID orderId, List<Item> items) {}

    private record ReserveBatchResponse(UUID orderId, List<UUID> reserveIds) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ConflictBody(List<ReservedItem> reservedItems) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        record ReservedItem(UUID reserveId, UUID productId, int qty) {}
    }

    public record ReserveResult(UUID orderId, List<UUID> reserveIds) {}

    public static class PartialReserveException extends RuntimeException {
        private final UUID orderId;
        private final List<UUID> reserveIds;

        public PartialReserveException(UUID orderId, List<UUID> reserveIds) {
            super("inventory reserve failed for order " + orderId);
            this.orderId = orderId;
            this.reserveIds = reserveIds;
        }

        public UUID getOrderId() { return orderId; }
        public List<UUID> getReserveIds() { return reserveIds; }
    }
}
