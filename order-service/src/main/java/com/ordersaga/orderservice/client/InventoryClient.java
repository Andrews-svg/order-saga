package com.ordersaga.orderservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

@Component
public class InventoryClient {

    private final RestClient restClient;

    public InventoryClient(RestClient.Builder builder,
                           @Value("${inventory-service.url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public ReserveResult reserve(UUID orderId, List<Item> items) {
        ReserveBatchResponse response = restClient.post()
                .uri("/inventory/reserves")
                .body(new ReserveBatchRequest(orderId, items))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new PartialReserveException(orderId, List.of());
                })
                .body(ReserveBatchResponse.class);
        return new ReserveResult(response.orderId(), response.reserveIds());
    }

    public record Item(UUID productId, int qty) {}

    private record ReserveBatchRequest(UUID orderId, List<Item> items) {}

    private record ReserveBatchResponse(UUID orderId, List<UUID> reserveIds) {}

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