package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.Reserve;
import com.ordersaga.inventoryservice.dto.ReserveBatchConflictResponse;
import com.ordersaga.inventoryservice.dto.ReserveBatchRequest;
import com.ordersaga.inventoryservice.dto.ReserveBatchResponse;
import com.ordersaga.inventoryservice.exception.InsufficientStockException;
import com.ordersaga.inventoryservice.exception.PartialReserveException;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ReserveBatchService {

    private static final Logger log = LoggerFactory.getLogger(ReserveBatchService.class);

    private final ReserveTxHelper txHelper;

    public ReserveBatchService(ReserveTxHelper txHelper) {
        this.txHelper = txHelper;
    }

    public ReserveBatchResponse reserveBatch(ReserveBatchRequest request, UUID correlationId) {
        UUID orderId = request.orderId();
        log.info("ReserveBatch requested: orderId={}, items={}", orderId, request.items().size());
        List<UUID> reserveIds = new ArrayList<>();
        List<ReserveBatchConflictResponse.ReservedItem> reservedItems = new ArrayList<>();

        for (ReserveBatchRequest.Item item : request.items()) {
            try {
                Reserve reserve = txHelper.reserveOne(orderId, item.productId(), item.qty(), correlationId);
                reserveIds.add(reserve.getId());
                reservedItems.add(new ReserveBatchConflictResponse.ReservedItem(
                        reserve.getId(), reserve.getProductId(), reserve.getQty()));
            } catch (InsufficientStockException ex) {
                throw new PartialReserveException(orderId, reservedItems, ex);
            }
        }

        try {
            txHelper.recordBatchReserved(orderId, List.copyOf(reserveIds), correlationId);
        } catch (RuntimeException ex) {
            txHelper.compensateRelease(List.copyOf(reserveIds));
            throw ex;
        }

        log.info("ReserveBatch reserved: orderId={}, count={}", orderId, reserveIds.size());
        return new ReserveBatchResponse(orderId, reserveIds);
    }
}