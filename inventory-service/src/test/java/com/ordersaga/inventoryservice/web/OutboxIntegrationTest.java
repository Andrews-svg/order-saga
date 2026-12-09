package com.ordersaga.inventoryservice.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.inventoryservice.AbstractIntegrationTest;
import com.ordersaga.inventoryservice.domain.Inventory;
import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.dto.ReleaseRequest;
import com.ordersaga.inventoryservice.dto.ReserveBatchRequest;
import com.ordersaga.inventoryservice.dto.ReserveRequest;
import com.ordersaga.inventoryservice.repository.IdempotencyKeyRepository;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    InventoryRepository inventoryRepository;

    @Autowired
    OutboxEventRepository outboxRepository;

    @Autowired
    IdempotencyKeyRepository keyRepository;

    @BeforeEach
    void cleanUp() {
        inventoryRepository.deleteAll();
        outboxRepository.deleteAll();
        keyRepository.deleteAll();
    }

    private UUID seedStock(int total, int reserved) {
        UUID id = UUID.randomUUID();
        Inventory inventory = new Inventory();
        inventory.setProductId(id);
        inventory.setAvailableQty(total - reserved);
        inventory.setReservedQty(reserved);
        inventoryRepository.save(inventory);
        return id;
    }

    @Test
    void reserve_createsPerItemStockReservedEnvelope() throws Exception {
        UUID id = seedStock(100, 0);
        UUID correlationId = UUID.randomUUID();

        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Correlation-Id", correlationId.toString());
        ResponseEntity<String> response = rest.postForEntity(
                "/inventory/reserve", new HttpEntity<>(new ReserveRequest(id, 30), h), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<OutboxEvent> events = outboxRepository.findAll();
        assertThat(events).hasSize(1);
        OutboxEvent event = events.get(0);
        assertThat(event.getId()).isNotNull();
        assertThat(event.getEventType()).isEqualTo("inventory.stock.reserved");
        assertThat(event.getAggregateId()).isEqualTo(id);
        assertThat(event.getPublishedAt()).isNull();

        JsonNode envelope = new ObjectMapper().readTree(event.getPayload());
        assertThat(envelope.get("messageId").asText()).isNotBlank();
        assertThat(envelope.get("correlationId").asText()).isEqualTo(correlationId.toString());
        assertThat(envelope.get("orderId").isNull()).isTrue();
        assertThat(envelope.get("eventType").asText()).isEqualTo("inventory.stock.reserved");
        assertThat(envelope.get("version").asInt()).isEqualTo(1);
        assertThat(envelope.get("timestamp").asText()).isNotBlank();

        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("productId").asText()).isEqualTo(id.toString());
        assertThat(payload.get("reservedQuantity").asInt()).isEqualTo(30);
        assertThat(payload.get("availableQuantity").asInt()).isEqualTo(70);
        assertThat(payload.get("totalQuantity").asInt()).isEqualTo(100);
    }

    @Test
    void release_createsPerItemStockReleasedEnvelope() throws Exception {
        UUID id = seedStock(100, 50);

        ResponseEntity<String> response = rest.postForEntity(
                "/inventory/release", new ReleaseRequest(id, 30), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<OutboxEvent> events = outboxRepository.findAll();
        assertThat(events).hasSize(1);
        OutboxEvent event = events.get(0);
        assertThat(event.getEventType()).isEqualTo("inventory.stock.released");
        assertThat(event.getAggregateId()).isEqualTo(id);

        JsonNode envelope = new ObjectMapper().readTree(event.getPayload());
        assertThat(envelope.get("orderId").isNull()).isTrue();
        assertThat(envelope.get("eventType").asText()).isEqualTo("inventory.stock.released");
        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("productId").asText()).isEqualTo(id.toString());
    }

    @Test
    void reserveBatch_createsSingleBatchReservedEnvelopeWithOrderId() throws Exception {
        UUID p1 = seedStock(100, 0);
        UUID p2 = seedStock(50, 0);
        UUID orderId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        ReserveBatchRequest body = new ReserveBatchRequest(orderId, List.of(
                new ReserveBatchRequest.Item(p1, 10),
                new ReserveBatchRequest.Item(p2, 5)));

        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Correlation-Id", correlationId.toString());
        ResponseEntity<String> response = rest.postForEntity(
                "/inventory/reserves", new HttpEntity<>(body, h), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<OutboxEvent> events = outboxRepository.findAll();
        assertThat(events).hasSize(3);
        List<OutboxEvent> batchEvents = events.stream()
                .filter(e -> "inventory.reserved".equals(e.getEventType()))
                .toList();
        assertThat(batchEvents).hasSize(1);
        assertThat(events.stream()
                .filter(e -> "inventory.stock.reserved".equals(e.getEventType()))
                .count()).isEqualTo(2);
        OutboxEvent event = batchEvents.get(0);
        assertThat(event.getEventType()).isEqualTo("inventory.reserved");
        assertThat(event.getAggregateId()).isEqualTo(orderId);

        JsonNode envelope = new ObjectMapper().readTree(event.getPayload());
        assertThat(envelope.get("correlationId").asText()).isEqualTo(correlationId.toString());
        assertThat(envelope.get("orderId").asText()).isEqualTo(orderId.toString());
        assertThat(envelope.get("eventType").asText()).isEqualTo("inventory.reserved");
        assertThat(envelope.get("version").asInt()).isEqualTo(1);

        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("orderId").asText()).isEqualTo(orderId.toString());
        assertThat(payload.get("reserveIds")).hasSize(2);
    }

    @Test
    void reserve_withoutCorrelationHeader_generatesOne() throws Exception {
        UUID id = seedStock(100, 0);

        ResponseEntity<String> response = rest.postForEntity(
                "/inventory/reserve", new ReserveRequest(id, 10), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        OutboxEvent event = outboxRepository.findAll().get(0);
        JsonNode envelope = new ObjectMapper().readTree(event.getPayload());
        assertThat(envelope.get("correlationId").asText()).isNotBlank();
    }

    @Test
    void reserve_insufficient_doesNotCreateOutboxEvent() {
        UUID id = seedStock(100, 95);

        ResponseEntity<String> response = rest.postForEntity(
                "/inventory/reserve", new ReserveRequest(id, 10), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(outboxRepository.findAll()).isEmpty();
    }
}
