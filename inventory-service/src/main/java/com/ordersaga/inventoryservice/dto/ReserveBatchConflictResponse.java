package com.ordersaga.inventoryservice.dto;

import java.util.List;
import java.util.UUID;

public record ReserveBatchConflictResponse(
        UUID orderId,
        String reason,
        List<ReservedItem> reservedItems
) {
    public record ReservedItem(UUID reserveId, UUID productId, int qty) {}
}