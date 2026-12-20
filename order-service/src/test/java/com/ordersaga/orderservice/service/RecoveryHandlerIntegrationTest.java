package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.OutboxEvent;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.OutboxEventRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import com.ordersaga.orderservice.domain.SagaStatus;

class RecoveryHandlerIntegrationTest extends AbstractIntegrationTest {

    @Autowired RecoveryHandler recoveryHandler;
    @Autowired OrderRepository orderRepository;
    @Autowired SagaStateRepository sagaStateRepository;
    @Autowired OutboxEventRepository outboxRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        sagaStateRepository.deleteAll();
        orderRepository.deleteAll();
    }

    private UUID seedReservedSaga(UUID orderId, int ageMinutes) {
        Order order = new Order();
        order.setId(orderId);
        order.setCustomerId(UUID.randomUUID());
        order.setStatus("CREATED");
        order.setTotalAmount(new BigDecimal("10.00"));
        orderRepository.save(order);

        SagaState saga = new SagaState();
        saga.setSagaId(UUID.randomUUID());
        saga.setOrderId(orderId);
        saga.setStatus(SagaStatus.RESERVED);
        saga.setCurrentStep("RESERVE");
        saga.setPayload("{\"reserveIds\":[],\"correlationId\":\"00000000-0000-0000-0000-000000000000\"}");
        sagaStateRepository.save(saga);

        jdbcTemplate.update("UPDATE saga_state SET updated_at = ? WHERE saga_id = ?",
                OffsetDateTime.now().minusMinutes(ageMinutes), saga.getSagaId());
        return saga.getSagaId();
    }

    @Test
    void recoverStale_completesStaleReservedSaga() {
        UUID orderId = UUID.randomUUID();
        UUID sagaId = seedReservedSaga(orderId, 6);

        int recovered = recoveryHandler.recoverStale();

        assertThat(recovered).isEqualTo(1);
        SagaState saga = sagaStateRepository.findById(sagaId).orElseThrow();
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.COMPLETED);
        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        assertThat(outbox.get(0).getEventType()).isEqualTo("order.created");
    }

    @Test
    void recoverStale_skipsFreshReservedSaga() {
        UUID orderId = UUID.randomUUID();
        UUID sagaId = seedReservedSaga(orderId, 1);

        int recovered = recoveryHandler.recoverStale();

        assertThat(recovered).isZero();
        assertThat(sagaStateRepository.findById(sagaId).orElseThrow().getStatus()).isEqualTo(SagaStatus.RESERVED);
        assertThat(outboxRepository.findAll()).isEmpty();
    }

    @Test
    void recoverStale_isIdempotent() {
        UUID orderId = UUID.randomUUID();
        seedReservedSaga(orderId, 6);

        recoveryHandler.recoverStale();
        int second = recoveryHandler.recoverStale();

        assertThat(second).isZero();
        assertThat(outboxRepository.findAll()).hasSize(1);
    }
}