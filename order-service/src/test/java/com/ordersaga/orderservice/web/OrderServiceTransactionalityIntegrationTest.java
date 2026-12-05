package com.ordersaga.orderservice.web;

import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.OrderRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class OrderServiceTransactionalityIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    OrderRepository orderRepository;

    @MockitoSpyBean
    SagaStateRepository sagaStateRepository;

    @BeforeEach
    void clean() {
        sagaStateRepository.deleteAll();
        orderRepository.deleteAll();
    }

    @Test
    void createOrder_whenSagaSaveFails_rollsBackOrder() {
        doThrow(new RuntimeException("saga save boom"))
                .when(sagaStateRepository).save(any(SagaState.class));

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

        assertThat(resp.getStatusCode().is5xxServerError())
                .as("POST /orders must fail (5xx) when saga save throws")
                .isTrue();
        assertThat(orderRepository.count())
                .as("Order must be rolled back when saga save fails")
                .isZero();
    }
}