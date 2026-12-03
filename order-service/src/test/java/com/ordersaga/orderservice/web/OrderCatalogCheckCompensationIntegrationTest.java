package com.ordersaga.orderservice.web;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.junit.jupiter.api.AfterEach;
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
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

class OrderCatalogCheckCompensationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    SagaStateRepository sagaStateRepository;

    @BeforeEach
    void clean() {
        sagaStateRepository.deleteAll();
        orderRepository.deleteAll();
    }

    @AfterEach
    void resetWireMock() {
        PRODUCT_SERVICE.resetAll();
        PRODUCT_SERVICE.stubFor(get(urlPathMatching("/products/.*"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"00000000-0000-0000-0000-000000000000\",\"name\":\"any\",\"price\":10.00}")));
    }

    @Test
    void createOrder_whenProductNotFound_returns422_cancelsOrder_failsSaga() {
        PRODUCT_SERVICE.stubFor(get(urlPathMatching("/products/.*"))
                .willReturn(aResponse().withStatus(404)));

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

        ResponseEntity<Map> resp = rest.postForEntity("/orders", new HttpEntity<>(body, h), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(resp.getBody().get("error")).isEqualTo("product_not_found");

        List<Order> orders = orderRepository.findAll();
        assertThat(orders).hasSize(1);
        Order order = orders.get(0);
        assertThat(order.getStatus()).isEqualTo("CANCELLED");

        SagaState saga = sagaStateRepository.findByOrderId(order.getId()).orElseThrow();
        assertThat(saga.getStatus()).isEqualTo("FAILED");
    }
}