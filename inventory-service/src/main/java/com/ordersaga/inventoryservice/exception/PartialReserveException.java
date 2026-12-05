package com.ordersaga.inventoryservice.exception;

import com.ordersaga.inventoryservice.dto.ReserveBatchConflictResponse;

import java.util.List;
import java.util.UUID;

public class PartialReserveException extends RuntimeException {

    private final UUID orderId;
    private final List<ReserveBatchConflictResponse.ReservedItem> reservedItems;

    public PartialReserveException(UUID orderId,
                                   List<ReserveBatchConflictResponse.ReservedItem> reservedItems,
                                   Throwable cause) {
        super("reserve batch failed, partial reserve: " + reservedItems.size() + " item(s)", cause);
        this.orderId = orderId;
        this.reservedItems = reservedItems;
    }

    public UUID getOrderId() { return orderId; }
    public List<ReserveBatchConflictResponse.ReservedItem> getReservedItems() { return reservedItems; }
}