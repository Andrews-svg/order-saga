package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.Reserve;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import com.ordersaga.inventoryservice.repository.ReserveRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class ReserveTxHelper {

    static final String STATUS_ACTIVE = "ACTIVE";
    static final String STATUS_RELEASED = "RELEASED";
    static final String EVENT_BATCH_RESERVED = "inventory.reserved";

    private final InventoryService inventoryService;
    private final InventoryRepository inventoryRepository;
    private final ReserveRepository reserveRepository;
    private final OutboxService outbox;

    public ReserveTxHelper(InventoryService inventoryService,
                           InventoryRepository inventoryRepository,
                           ReserveRepository reserveRepository,
                           OutboxService outbox) {
        this.inventoryService = inventoryService;
        this.inventoryRepository = inventoryRepository;
        this.reserveRepository = reserveRepository;
        this.outbox = outbox;
    }

    @Transactional
    public Reserve reserveOne(UUID orderId, UUID productId, int qty, UUID correlationId) {
        inventoryService.reserve(productId, qty, correlationId);
        Reserve reserve = new Reserve();
        reserve.setId(UUID.randomUUID());
        reserve.setOrderId(orderId);
        reserve.setProductId(productId);
        reserve.setQty(qty);
        reserve.setStatus(STATUS_ACTIVE);
        return reserveRepository.save(reserve);
    }

    @Transactional
    public void recordBatchReserved(UUID orderId, List<UUID> reserveIds, UUID correlationId) {
        outbox.record(EVENT_BATCH_RESERVED, orderId, correlationId, orderId,
                Map.of("orderId", orderId, "reserveIds", reserveIds));
    }

    @Transactional
    public void compensateRelease(List<UUID> reserveIds) {
        for (UUID reserveId : reserveIds) {
            Reserve reserve = reserveRepository.findById(reserveId).orElse(null);
            if (reserve == null || STATUS_RELEASED.equals(reserve.getStatus())) {
                continue;
            }
            inventoryRepository.release(reserve.getProductId(), reserve.getQty());
            reserve.setStatus(STATUS_RELEASED);
            reserveRepository.save(reserve);
        }
    }
}