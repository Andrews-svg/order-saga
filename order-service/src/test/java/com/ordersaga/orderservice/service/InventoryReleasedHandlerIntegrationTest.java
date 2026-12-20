package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.OutboxEvent;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.OutboxEventRepository;
import com.ordersaga.orderservice.repository.ProcessedMessageRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import com.ordersaga.orderservice.domain.SagaStatus;

class InventoryReleasedHandlerIntegrationTest extends AbstractIntegrationTest {

    @Autowired InventoryReleasedHandler handler;
    @Autowired OrderRepository orderRepository;
    @Autowired SagaStateRepository sagaStateRepository;
    @Autowired OutboxEventRepository outboxRepository;
    @Autowired ProcessedMessageRepository processedMessageRepository;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        processedMessageRepository.deleteAll();
        sagaStateRepository.deleteAll();
        orderRepository.deleteAll();
    }

    private UUID seedOrderWithSaga(UUID orderId) {
        Order order = new Order();
        order.setId(orderId);
        order.setCustomerId(UUID.randomUUID());
        order.setStatus("CREATED");
        order.setTotalAmount(new BigDecimal("10.00"));
        orderRepository.save(order);

        SagaState saga = new SagaState();
        saga.setSagaId(UUID.randomUUID());
        saga.setOrderId(orderId);
        saga.setStatus(SagaStatus.COMPENSATING);
        saga.setCurrentStep("RESERVE");
        saga.setPayload("{\"reserveIds\":[],\"correlationId\":\"00000000-0000-0000-0000-000000000000\"}");
        sagaStateRepository.save(saga);
        return saga.getSagaId();
    }

    private String envelope(UUID messageId, UUID correlationId, UUID orderId) {
        return """
                {"messageId":"%s","correlationId":"%s","orderId":"%s","eventType":"inventory.released","version":1,
                 "payload":{"reserveIds":[],"releasedAt":"2026-12-10T00:00:00Z"}}
                """.formatted(messageId, correlationId, orderId);
    }

    @Test
    void handle_marksSagaCompensated_orderCancelled_publishesOrderCancelled() throws Exception {
        UUID orderId = UUID.randomUUID();
        seedOrderWithSaga(orderId);
        UUID messageId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        handler.handle(envelope(messageId, correlationId, orderId));

        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getStatus()).isEqualTo("CANCELLED");
        SagaState saga = sagaStateRepository.findByOrderId(orderId).orElseThrow();
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(processedMessageRepository.existsById(messageId)).isTrue();

        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        assertThat(outbox.get(0).getEventType()).isEqualTo("order.cancelled");
        assertThat(outbox.get(0).getAggregateId()).isEqualTo(orderId);
        JsonNode env = new ObjectMapper().readTree(outbox.get(0).getPayload());
        assertThat(env.get("sagaId").asText()).isEqualTo(saga.getSagaId().toString());
        assertThat(env.get("payload").get("reason").asText()).isEqualTo("inventory_unavailable");
    }

    @Test
    void handle_duplicateMessage_isIdempotent() {
        UUID orderId = UUID.randomUUID();
        seedOrderWithSaga(orderId);
        UUID messageId = UUID.randomUUID();
        String msg = envelope(messageId, UUID.randomUUID(), orderId);

        handler.handle(msg);
        handler.handle(msg);

        assertThat(outboxRepository.findAll()).hasSize(1);
        assertThat(processedMessageRepository.count()).isEqualTo(1);
    }
}