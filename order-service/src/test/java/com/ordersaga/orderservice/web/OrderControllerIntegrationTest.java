package com.ordersaga.orderservice.web;

import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import com.ordersaga.orderservice.domain.OutboxEvent;
import com.ordersaga.orderservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    SagaStateRepository sagaStateRepository;

    @Autowired
    OutboxEventRepository outboxRepository;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        sagaStateRepository.deleteAll();
        orderRepository.deleteAll();
    }

    private ResponseEntity<Map> postOrder(Object body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return rest.postForEntity("/orders", new HttpEntity<>(body, h), Map.class);
    }

    @Test
    void createOrder_returns201_persistsOrderAndSagaState() {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Map<String, Object> body = Map.of(
                "customerId", customerId.toString(),
                "items", List.of(Map.of(
                        "productId", productId.toString(),
                        "qty", 2,
                        "price", "49.99"
                ))
        );

        ResponseEntity<Map> resp = postOrder(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resp.getBody()).containsKeys("orderId", "status");
        assertThat(resp.getBody().get("status")).isEqualTo("CONFIRMED");

        UUID orderId = UUID.fromString(resp.getBody().get("orderId").toString());
        Order order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getCustomerId()).isEqualTo(customerId);
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
        assertThat(order.getTotalAmount()).isEqualByComparingTo(new BigDecimal("99.98"));
        assertThat(order.getItems()).hasSize(1);

        SagaState saga = sagaStateRepository.findByOrderId(orderId).orElseThrow();
        assertThat(saga.getStatus()).isEqualTo("COMPLETED");
        assertThat(saga.getCurrentStep()).isEqualTo("CONFIRM_ORDER");

        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        assertThat(outbox.get(0).getEventType()).isEqualTo("order.created");
        assertThat(outbox.get(0).getAggregateId()).isEqualTo(orderId);
        assertThat(outbox.get(0).getPublishedAt()).isNull();
    }

    @Test
    void createOrder_emptyItems_returns400() {
        Map<String, Object> body = Map.of(
                "customerId", UUID.randomUUID().toString(),
                "items", List.of()
        );

        ResponseEntity<Map> resp = postOrder(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(orderRepository.count()).isZero();
    }

    @Test
    void createOrder_invalidQty_returns400() {
        Map<String, Object> body = Map.of(
                "customerId", UUID.randomUUID().toString(),
                "items", List.of(Map.of(
                        "productId", UUID.randomUUID().toString(),
                        "qty", 0,
                        "price", "10.00"
                ))
        );

        ResponseEntity<Map> resp = postOrder(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(orderRepository.count()).isZero();
    }
}
