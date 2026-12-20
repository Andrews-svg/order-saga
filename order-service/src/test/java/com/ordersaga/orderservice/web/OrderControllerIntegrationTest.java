package com.ordersaga.orderservice.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import com.ordersaga.orderservice.domain.SagaStatus;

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

    private ResponseEntity<Map> postOrder(Object body, String correlationId) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (correlationId != null) {
            h.set("X-Correlation-Id", correlationId);
        }
        return rest.postForEntity("/orders", new HttpEntity<>(body, h), Map.class);
    }

    private ResponseEntity<Map> postOrder(Object body) {
        return postOrder(body, null);
    }

    @Test
    void createOrder_returns201_persistsOrderAndSagaState_andPublishesEnvelope() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        Map<String, Object> body = Map.of(
                "customerId", customerId.toString(),
                "items", List.of(Map.of(
                        "productId", productId.toString(),
                        "qty", 2,
                        "price", "49.99"
                ))
        );

        ResponseEntity<Map> resp = postOrder(body, correlationId.toString());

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
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.COMPLETED);
        assertThat(saga.getCurrentStep()).isEqualTo("CONFIRM_ORDER");

        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        OutboxEvent event = outbox.get(0);
        assertThat(event.getEventType()).isEqualTo("order.created");
        assertThat(event.getAggregateId()).isEqualTo(orderId);
        assertThat(event.getPublishedAt()).isNull();

        JsonNode envelope = new ObjectMapper().readTree(event.getPayload());
        assertThat(envelope.get("messageId").asText()).isNotBlank();
        assertThat(envelope.get("correlationId").asText()).isEqualTo(correlationId.toString());
        assertThat(envelope.get("sagaId").asText()).isEqualTo(saga.getSagaId().toString());
        assertThat(envelope.get("orderId").asText()).isEqualTo(orderId.toString());
        assertThat(envelope.get("eventType").asText()).isEqualTo("order.created");
        assertThat(envelope.get("version").asInt()).isEqualTo(1);
        assertThat(envelope.get("timestamp").asText()).isNotBlank();
        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("customerId").asText()).isEqualTo(customerId.toString());
        assertThat(payload.get("totalAmount").decimalValue()).isEqualByComparingTo(new BigDecimal("99.98"));
        assertThat(payload.get("items")).hasSize(1);
        assertThat(payload.get("items").get(0).get("productId").asText()).isEqualTo(productId.toString());
        assertThat(payload.get("items").get(0).get("qty").asInt()).isEqualTo(2);

        INVENTORY_SERVICE.verify(postRequestedFor(urlPathEqualTo("/inventory/reserves"))
                .withHeader("X-Correlation-Id", matching(correlationId.toString())));

        PRODUCT_SERVICE.verify(getRequestedFor(urlPathEqualTo("/products/" + productId))
                .withHeader("X-Correlation-Id", matching(correlationId.toString())));
    }

    @Test
    void createOrder_withoutCorrelationHeader_generatesOne() throws Exception {
        UUID customerId = UUID.randomUUID();
        Map<String, Object> body = Map.of(
                "customerId", customerId.toString(),
                "items", List.of(Map.of(
                        "productId", UUID.randomUUID().toString(),
                        "qty", 1,
                        "price", "10.00"
                ))
        );

        ResponseEntity<Map> resp = postOrder(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        List<OutboxEvent> outbox = outboxRepository.findAll();
        JsonNode envelope = new ObjectMapper().readTree(outbox.get(0).getPayload());
        assertThat(envelope.get("correlationId").asText()).isNotBlank();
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