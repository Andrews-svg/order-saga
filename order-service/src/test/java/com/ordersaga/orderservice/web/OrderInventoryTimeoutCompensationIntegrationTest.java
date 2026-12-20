package com.ordersaga.orderservice.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.AbstractIntegrationTest;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import com.ordersaga.orderservice.domain.SagaStatus;

class OrderInventoryTimeoutCompensationIntegrationTest extends AbstractIntegrationTest {

    @Autowired TestRestTemplate rest;
    @Autowired OrderRepository orderRepository;
    @Autowired SagaStateRepository sagaStateRepository;
    @Autowired OutboxEventRepository outboxRepository;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        sagaStateRepository.deleteAll();
        orderRepository.deleteAll();
    }

    private ResponseEntity<Map> postOrder() {
        Map<String, Object> body = Map.of(
                "customerId", UUID.randomUUID().toString(),
                "items", List.of(Map.of(
                        "productId", UUID.randomUUID().toString(),
                        "qty", 1,
                        "price", "10.00"
                ))
        );
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return rest.postForEntity("/orders", new HttpEntity<>(body, h), Map.class);
    }

    @Test
    void createOrder_whenInventoryTimeout_returns503_compensating_andReleaseCommand() throws Exception {
        INVENTORY_SERVICE.stubFor(post(urlPathMatching("/inventory/reserves"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withFixedDelay(3500)
                        .withBody("{\"orderId\":\"00000000-0000-0000-0000-000000000000\",\"reserveIds\":[]}")));

        ResponseEntity<Map> resp = postOrder();

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(resp.getBody().get("error")).isEqualTo("inventory_unavailable");

        UUID orderId = UUID.fromString(resp.getBody().get("message").toString().replaceAll(".*order (.*)", "$1"));
        SagaState saga = sagaStateRepository.findByOrderId(orderId).orElseThrow();
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.COMPENSATING);

        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        assertThat(outbox.get(0).getEventType()).isEqualTo("inventory.release.command");
        assertThat(outbox.get(0).getAggregateId()).isEqualTo(orderId);
        JsonNode env = new ObjectMapper().readTree(outbox.get(0).getPayload());
        assertThat(env.get("payload").get("reason").asText()).isEqualTo("saga_compensation");

        INVENTORY_SERVICE.verify(2, postRequestedFor(urlPathMatching("/inventory/reserves")));
    }
}