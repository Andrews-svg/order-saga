package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.Inventory;
import com.ordersaga.inventoryservice.dto.StockResponse;
import com.ordersaga.inventoryservice.exception.InsufficientStockException;
import com.ordersaga.inventoryservice.exception.StockNotFoundException;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class InventoryService {

    static final String EVENT_STOCK_RESERVED = "inventory.stock.reserved";
    static final String EVENT_STOCK_RELEASED = "inventory.stock.released";

    private final InventoryRepository repository;
    private final OutboxService outbox;

    public InventoryService(InventoryRepository repository, OutboxService outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Transactional
    public StockResponse setStock(UUID productId, int totalQuantity) {
        Inventory inventory = repository.findById(productId).orElseGet(() -> {
            Inventory inv = new Inventory();
            inv.setProductId(productId);
            inv.setReservedQty(0);
            return inv;
        });
        int availableQty = totalQuantity - inventory.getReservedQty();
        if (availableQty < 0) {
            throw new InsufficientStockException(
                    "Cannot set total=" + totalQuantity
                            + " below already reserved=" + inventory.getReservedQty()
                            + " for product " + productId);
        }
        inventory.setAvailableQty(availableQty);
        return toResponse(repository.save(inventory));
    }

    @Transactional
    public StockResponse reserve(UUID productId, int quantity, UUID correlationId) {
        int updated = repository.reserve(productId, quantity);
        if (updated == 0) {
            Inventory inv = repository.findById(productId)
                    .orElseThrow(() -> new StockNotFoundException(productId));
            throw new InsufficientStockException(productId, inv.getAvailableQty(), quantity);
        }
        Inventory inventory = repository.findById(productId)
                .orElseThrow(() -> new StockNotFoundException(productId));
        StockResponse response = toResponse(inventory);
        outbox.record(EVENT_STOCK_RESERVED, productId, correlationId, null, response);
        return response;
    }

    @Transactional
    public StockResponse release(UUID productId, int quantity, UUID correlationId) {
        int updated = repository.release(productId, quantity);
        if (updated == 0) {
            Inventory inventory = repository.findById(productId)
                    .orElseThrow(() -> new StockNotFoundException(productId));
            throw new InsufficientStockException(
                    "Cannot release " + quantity
                            + " for product " + productId
                            + ": only " + inventory.getReservedQty() + " reserved");
        }
        Inventory inventory = repository.findById(productId)
                .orElseThrow(() -> new StockNotFoundException(productId));
        StockResponse response = toResponse(inventory);
        outbox.record(EVENT_STOCK_RELEASED, productId, correlationId, null, response);
        return response;
    }

    @Transactional(readOnly = true)
    public StockResponse get(UUID productId) {
        Inventory inventory = repository.findById(productId)
                .orElseThrow(() -> new StockNotFoundException(productId));
        return toResponse(inventory);
    }

    private StockResponse toResponse(Inventory inventory) {
        int availableQty = inventory.getAvailableQty();
        int reservedQty = inventory.getReservedQty();
        int totalQty = availableQty + reservedQty;
        return new StockResponse(
                inventory.getProductId(),
                totalQty,
                reservedQty,
                availableQty
        );
    }
}