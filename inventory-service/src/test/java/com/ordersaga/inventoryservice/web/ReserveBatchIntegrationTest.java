package com.ordersaga.inventoryservice.web;

import com.ordersaga.inventoryservice.AbstractIntegrationTest;
import com.ordersaga.inventoryservice.domain.Reserve;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import com.ordersaga.inventoryservice.repository.ReserveRepository;
import com.ordersaga.inventoryservice.service.InventoryService;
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

import static org.assertj.core.api.Assertions.assertThat;

class ReserveBatchIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    InventoryService inventoryService;

    @Autowired
    InventoryRepository inventoryRepository;

    @Autowired
    ReserveRepository reserveRepository;

    @BeforeEach
    void clean() {
        reserveRepository.deleteAll();
        inventoryRepository.deleteAll();
    }

    private ResponseEntity<Map> post(Object body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return rest.postForEntity("/inventory/reserves", new HttpEntity<>(body, h), Map.class);
    }

    @Test
    void reserveBatch_allItemsAvailable_returns200AndPersistsActiveReserves() {
        UUID orderId = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        inventoryService.setStock(p1, 10);
        inventoryService.setStock(p2, 5);

        Map<String, Object> body = Map.of(
                "orderId", orderId.toString(),
                "items", List.of(
                        Map.of("productId", p1.toString(), "qty", 2),
                        Map.of("productId", p2.toString(), "qty", 3)
                )
        );

        ResponseEntity<Map> resp = post(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().get("orderId")).isEqualTo(orderId.toString());
        List<?> reserveIds = (List<?>) resp.getBody().get("reserveIds");
        assertThat(reserveIds).hasSize(2);

        List<Reserve> reserves = reserveRepository.findByOrderId(orderId);
        assertThat(reserves).hasSize(2);
        assertThat(reserves).allMatch(r -> "ACTIVE".equals(r.getStatus()));
    }

    @Test
    void reserveBatch_secondItemInsufficient_returns409WithPartialReserved() {
        UUID orderId = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        inventoryService.setStock(p1, 10);
        inventoryService.setStock(p2, 1);

        Map<String, Object> body = Map.of(
                "orderId", orderId.toString(),
                "items", List.of(
                        Map.of("productId", p1.toString(), "qty", 2),
                        Map.of("productId", p2.toString(), "qty", 5)
                )
        );

        ResponseEntity<Map> resp = post(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resp.getBody().get("orderId")).isEqualTo(orderId.toString());
        assertThat(resp.getBody().get("reason")).isEqualTo("inventory_unavailable");
        List<?> reservedItems = (List<?>) resp.getBody().get("reservedItems");
        assertThat(reservedItems).hasSize(1);

        List<Reserve> reserves = reserveRepository.findByOrderId(orderId);
        assertThat(reserves).hasSize(1);
        assertThat(reserves.get(0).getProductId()).isEqualTo(p1);
        assertThat(reserves.get(0).getQty()).isEqualTo(2);
        assertThat(reserves.get(0).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void reserveBatch_emptyItems_returns400() {
        Map<String, Object> body = Map.of(
                "orderId", UUID.randomUUID().toString(),
                "items", List.of()
        );

        ResponseEntity<Map> resp = post(body);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(reserveRepository.count()).isZero();
    }
}