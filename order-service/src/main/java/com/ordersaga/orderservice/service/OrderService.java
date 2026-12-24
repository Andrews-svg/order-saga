package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.client.InventoryClient;
import com.ordersaga.orderservice.client.ProductClient;
import com.ordersaga.orderservice.metrics.SagaCompensationMetrics;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.dto.OrderResponse;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderTxHelper txHelper;
    private final ProductClient productClient;
    private final InventoryClient inventoryClient;
    private final SagaCompensationMetrics compensationMetrics;

    public OrderService(OrderTxHelper txHelper,
                        ProductClient productClient,
                        InventoryClient inventoryClient,
                        SagaCompensationMetrics compensationMetrics) {
        this.txHelper = txHelper;
        this.productClient = productClient;
        this.inventoryClient = inventoryClient;
        this.compensationMetrics = compensationMetrics;
    }

    public OrderResponse createOrder(OrderRequest request, UUID correlationId) {
        OrderTxHelper.Created created = txHelper.createOrderAndSaga(request, correlationId);
        log.info("Order created: orderId={}, sagaId={}", created.orderId(), created.sagaId());

        try {
            productClient.getProduct(request.items().get(0).productId());
            txHelper.markProductChecked(created.sagaId());
        } catch (ProductClient.ProductNotFoundException | ProductClient.ProductUnavailableException ex) {
            txHelper.markFailed(created.sagaId(), created.orderId());
            throw ex;
        }

        List<InventoryClient.Item> items = request.items().stream()
                .map(i -> new InventoryClient.Item(i.productId(), i.qty()))
                .toList();

        try {
            InventoryClient.ReserveResult reserved = inventoryClient.reserve(created.orderId(), items, correlationId);
            txHelper.markReserved(created.sagaId(), reserved.reserveIds(), correlationId);
            txHelper.confirmOrder(created.sagaId(), created.orderId(), correlationId);
            log.info("Order confirmed: orderId={}, sagaId={}", created.orderId(), created.sagaId());
            return new OrderResponse(created.orderId(), OrderTxHelper.ORDER_CONFIRMED);
        } catch (InventoryClient.PartialReserveException ex) {
            txHelper.markCompensating(created.sagaId(), ex.getReserveIds(), correlationId);
            compensationMetrics.recordCompensation("partial_reserve");
            throw ex;
        }
        catch (InventoryClient.InventoryUnavailableException ex) {
            txHelper.markCompensating(created.sagaId(), List.of(), correlationId);
            compensationMetrics.recordCompensation("inventory_unavailable");
            throw ex;
        }
    }
}