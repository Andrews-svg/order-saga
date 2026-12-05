package com.ordersaga.inventoryservice.dto;

import java.util.List;
import java.util.UUID;

public record ReserveBatchResponse(UUID orderId, List<UUID> reserveIds) {
}