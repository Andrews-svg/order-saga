package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.client.ProductClient;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.dto.OrderResponse;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private final OrderTxHelper txHelper;
    private final ProductClient productClient;

    public OrderService(OrderTxHelper txHelper, ProductClient productClient) {
        this.txHelper = txHelper;
        this.productClient = productClient;
    }

    public OrderResponse createOrder(OrderRequest request) {
        OrderTxHelper.Created created = txHelper.createOrderAndSaga(request);

        try {
            productClient.getProduct(request.items().get(0).productId());
            txHelper.markProductChecked(created.sagaId());
            return new OrderResponse(created.orderId(), OrderTxHelper.ORDER_CREATED);
        } catch (ProductClient.ProductNotFoundException ex) {
            txHelper.markFailed(created.sagaId(), created.orderId());
            throw ex;
        }
    }
}
