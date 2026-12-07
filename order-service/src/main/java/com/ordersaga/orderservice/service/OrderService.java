package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.client.InventoryClient;
import com.ordersaga.orderservice.client.ProductClient;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.dto.OrderResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderTxHelper txHelper;
    private final ProductClient productClient;
    private final InventoryClient inventoryClient;

    public OrderService(OrderTxHelper txHelper,
                        ProductClient productClient,
                        InventoryClient inventoryClient) {
        this.txHelper = txHelper;
        this.productClient = productClient;
        this.inventoryClient = inventoryClient;
    }

    public OrderResponse createOrder(OrderRequest request) {
        OrderTxHelper.Created created = txHelper.createOrderAndSaga(request);

        try {
            productClient.getProduct(request.items().get(0).productId());
            txHelper.markProductChecked(created.sagaId());
        } catch (ProductClient.ProductNotFoundException ex) {
            txHelper.markFailed(created.sagaId(), created.orderId());
            throw ex;
        }

        List<InventoryClient.Item> items = request.items().stream()
                .map(i -> new InventoryClient.Item(i.productId(), i.qty()))
                .toList();

        try {
            InventoryClient.ReserveResult reserved = inventoryClient.reserve(created.orderId(), items);
            txHelper.markReserved(created.sagaId(), reserved.reserveIds());
            txHelper.confirmOrder(created.sagaId(), created.orderId());
            return new OrderResponse(created.orderId(), OrderTxHelper.ORDER_CONFIRMED);
        } catch (InventoryClient.PartialReserveException ex) {
            txHelper.markCompensating(created.sagaId(), ex.getReserveIds());
            throw ex;
        }
    }
}
