package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.OrderItem;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class OrderTxHelper {

    static final String ORDER_CREATED = "CREATED";
    static final String ORDER_CONFIRMED = "CONFIRMED";
    static final String ORDER_CANCELLED = "CANCELLED";
    static final String SAGA_STARTED = "STARTED";
    static final String SAGA_PRODUCT_CHECKED = "PRODUCT_CHECKED";
    static final String SAGA_RESERVED = "RESERVED";
    static final String SAGA_COMPLETED = "COMPLETED";
    static final String SAGA_COMPENSATING = "COMPENSATING";
    static final String SAGA_COMPENSATED = "COMPENSATED";
    static final String EVENT_ORDER_CANCELLED = "order.cancelled";
    static final String SAGA_FAILED = "FAILED";
    static final String STEP_CREATE_ORDER = "CREATE_ORDER";
    static final String STEP_CHECK_CATALOG = "CHECK_CATALOG";
    static final String STEP_RESERVE = "RESERVE";
    static final String STEP_CONFIRM = "CONFIRM_ORDER";
    static final String EVENT_RELEASE_COMMAND = "inventory.release.command";

    private final OrderRepository orderRepository;
    private final SagaStateRepository sagaStateRepository;
    private final ObjectMapper objectMapper;
    private final OutboxService outboxService;

    public OrderTxHelper(OrderRepository orderRepository,
                         SagaStateRepository sagaStateRepository,
                         ObjectMapper objectMapper,
                         OutboxService outboxService) {
        this.orderRepository = orderRepository;
        this.sagaStateRepository = sagaStateRepository;
        this.objectMapper = objectMapper;
        this.outboxService = outboxService;
    }

    @Transactional
    public Created createOrderAndSaga(OrderRequest request, UUID correlationId) {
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
        saga.setPayload(toJson(Map.of("correlationId", correlationId)));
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
    public void markReserved(UUID sagaId, List<UUID> reserveIds, UUID correlationId) {
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        saga.setStatus(SAGA_RESERVED);
        saga.setCurrentStep(STEP_RESERVE);
        saga.setPayload(toJson(Map.of("reserveIds", reserveIds, "correlationId", correlationId)));
        sagaStateRepository.save(saga);
    }

    @Transactional
    public void markCompensating(UUID sagaId, List<UUID> reserveIds, UUID correlationId) {
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        saga.setStatus(SAGA_COMPENSATING);
        saga.setCurrentStep(STEP_RESERVE);
        saga.setPayload(toJson(Map.of("reserveIds", reserveIds, "correlationId", correlationId)));
        sagaStateRepository.save(saga);

        outboxService.record(EVENT_RELEASE_COMMAND, saga.getOrderId(), sagaId, correlationId, saga.getOrderId(),
                Map.of("reserveIds", reserveIds, "reason", "saga_compensation"));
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

    @Transactional
    public void confirmOrder(UUID sagaId, UUID orderId, UUID correlationId) {
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        saga.setStatus(SAGA_COMPLETED);
        saga.setCurrentStep(STEP_CONFIRM);
        sagaStateRepository.save(saga);

        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(ORDER_CONFIRMED);
        orderRepository.save(order);

        List<Map<String, Object>> itemsPayload = order.getItems().stream()
                .map(i -> Map.<String, Object>of(
                        "productId", i.getProductId(),
                        "qty", i.getQty(),
                        "price", i.getPrice()))
                .toList();
        Map<String, Object> payload = Map.of(
                "customerId", order.getCustomerId(),
                "totalAmount", order.getTotalAmount(),
                "items", itemsPayload);

        outboxService.record("order.created", orderId, sagaId, correlationId, orderId, payload);
    }

    @Transactional
    public void markCompensated(UUID sagaId, UUID orderId, UUID correlationId) {
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        saga.setStatus(SAGA_COMPENSATED);
        sagaStateRepository.save(saga);

        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(ORDER_CANCELLED);
        orderRepository.save(order);

        outboxService.record(EVENT_ORDER_CANCELLED, orderId, sagaId, correlationId, orderId,
                Map.of("reason", "inventory_unavailable"));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("cannot serialize saga payload", ex);
        }
    }

    public record Created(UUID orderId, UUID sagaId) {
    }
}
