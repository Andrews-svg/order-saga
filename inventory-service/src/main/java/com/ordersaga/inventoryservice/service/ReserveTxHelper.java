package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.Reserve;
import com.ordersaga.inventoryservice.repository.ReserveRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class ReserveTxHelper {

    static final String STATUS_ACTIVE = "ACTIVE";

    private final InventoryService inventoryService;
    private final ReserveRepository reserveRepository;

    public ReserveTxHelper(InventoryService inventoryService, ReserveRepository reserveRepository) {
        this.inventoryService = inventoryService;
        this.reserveRepository = reserveRepository;
    }

    @Transactional
    public Reserve reserveOne(UUID orderId, UUID productId, int qty) {
        inventoryService.reserve(productId, qty);
        Reserve reserve = new Reserve();
        reserve.setId(UUID.randomUUID());
        reserve.setOrderId(orderId);
        reserve.setProductId(productId);
        reserve.setQty(qty);
        reserve.setStatus(STATUS_ACTIVE);
        return reserveRepository.save(reserve);
    }
}
