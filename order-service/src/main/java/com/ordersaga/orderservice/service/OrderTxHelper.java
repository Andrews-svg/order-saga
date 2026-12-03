package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.OrderItem;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Component
public class OrderTxHelper {

    static final String ORDER_CREATED = "CREATED";
    static final String ORDER_CANCELLED = "CANCELLED";
    static final String SAGA_STARTED = "STARTED";
    static final String SAGA_PRODUCT_CHECKED = "PRODUCT_CHECKED";
    static final String SAGA_FAILED = "FAILED";
    static final String STEP_CREATE_ORDER = "CREATE_ORDER";
    static final String STEP_CHECK_CATALOG = "CHECK_CATALOG";

    private final OrderRepository orderRepository;
    private final SagaStateRepository sagaStateRepository;

    public OrderTxHelper(OrderRepository orderRepository, SagaStateRepository sagaStateRepository) {
        this.orderRepository = orderRepository;
        this.sagaStateRepository = sagaStateRepository;
    }

    @Transactional
    public Created createOrderAndSaga(OrderRequest request) {
        Order order = new Order();
        order.setId(UUID.randomUUID());
        order.setCustomerId(request.customerId());
        order.setStatus(ORDER_CREATED);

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
        saga.setStatus(SAGA_STARTED);
        saga.setCurrentStep(STEP_CREATE_ORDER);
        saga.setPayload("{}");
        sagaStateRepository.save(saga);

        return new Created(order.getId(), saga.getSagaId());
    }

    @Transactional
    public void markProductChecked(UUID sagaId) {
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        saga.setStatus(SAGA_PRODUCT_CHECKED);
        saga.setCurrentStep(STEP_CHECK_CATALOG);
        sagaStateRepository.save(saga);
    }

    @Transactional
    public void markFailed(UUID sagaId, UUID orderId) {
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        saga.setStatus(SAGA_FAILED);
        sagaStateRepository.save(saga);

        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(ORDER_CANCELLED);
        orderRepository.save(order);
    }

    public record Created(UUID orderId, UUID sagaId) {
    }
}