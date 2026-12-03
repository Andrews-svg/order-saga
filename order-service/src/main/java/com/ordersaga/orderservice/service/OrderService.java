package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.OrderItem;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.dto.OrderResponse;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class OrderService {

    static final String ORDER_STATUS_CREATED = "CREATED";
    static final String SAGA_STATUS_STARTED = "STARTED";
    static final String STEP_CREATE_ORDER = "CREATE_ORDER";

    private final OrderRepository orderRepository;
    private final SagaStateRepository sagaStateRepository;

    public OrderService(OrderRepository orderRepository, SagaStateRepository sagaStateRepository) {
        this.orderRepository = orderRepository;
        this.sagaStateRepository = sagaStateRepository;
    }

    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        Order order = new Order();
        order.setId(UUID.randomUUID());
        order.setCustomerId(request.customerId());
        order.setStatus(ORDER_STATUS_CREATED);

        BigDecimal total = BigDecimal.ZERO;
        for (OrderRequest.Item i : request.items()) {
            OrderItem item = new OrderItem();
            item.setId(UUID.randomUUID());
            item.setOrder(order);
            item.setProductId(i.productId());
            item.setQty(i.qty());
            item.setPrice(i.price());
            order.getItems().add(item);
            total = total.add(i.price().multiply(BigDecimal.valueOf(i.qty())));
        }
        order.setTotalAmount(total);
        orderRepository.save(order);

        SagaState saga = new SagaState();
        saga.setSagaId(UUID.randomUUID());
        saga.setOrderId(order.getId());
        saga.setStatus(SAGA_STATUS_STARTED);
        saga.setCurrentStep(STEP_CREATE_ORDER);
        saga.setPayload("{}");
        sagaStateRepository.save(saga);

        return new OrderResponse(order.getId(), order.getStatus());
    }
}
