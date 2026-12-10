package com.ordersaga.inventoryservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.inventoryservice.AbstractIntegrationTest;
import com.ordersaga.inventoryservice.domain.Inventory;
import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.domain.Reserve;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import com.ordersaga.inventoryservice.repository.ProcessedMessageRepository;
import com.ordersaga.inventoryservice.repository.ReserveRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReleaseCommandHandlerIntegrationTest extends AbstractIntegrationTest {

    @Autowired ReleaseCommandHandler handler;
    @Autowired ReserveRepository reserveRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired OutboxEventRepository outboxRepository;
    @Autowired ProcessedMessageRepository processedMessageRepository;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        processedMessageRepository.deleteAll();
        reserveRepository.deleteAll();
        inventoryRepository.deleteAll();
    }

    private Reserve seedReserve(UUID orderId, UUID productId, int qty) {
        Inventory inv = new Inventory();
        inv.setProductId(productId);
        inv.setAvailableQty(100 - qty);
        inv.setReservedQty(qty);
        inventoryRepository.save(inv);

        Reserve r = new Reserve();
        r.setId(UUID.randomUUID());
        r.setOrderId(orderId);
        r.setProductId(productId);
        r.setQty(qty);
        r.setStatus("ACTIVE");
        return reserveRepository.save(r);
    }

    private String envelope(UUID messageId, UUID correlationId, UUID orderId, UUID reserveId) {
        return """
                {"messageId":"%s","correlationId":"%s","orderId":"%s","eventType":"inventory.release.command","version":1,
                 "payload":{"reserveIds":["%s"],"reason":"saga_compensation"}}
                """.formatted(messageId, correlationId, orderId, reserveId);
    }

    @Test
    void handle_releasesReserves_publishesReleased_savesProcessedMessage() throws Exception {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Reserve r = seedReserve(orderId, productId, 3);
        UUID messageId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        handler.handle(envelope(messageId, correlationId, orderId, r.getId()));

        Reserve reloaded = reserveRepository.findById(r.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo("RELEASED");
        Inventory inv = inventoryRepository.findById(productId).orElseThrow();
        assertThat(inv.getAvailableQty()).isEqualTo(100);

        assertThat(processedMessageRepository.existsById(messageId)).isTrue();

        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        assertThat(outbox.get(0).getEventType()).isEqualTo("inventory.released");
        assertThat(outbox.get(0).getAggregateId()).isEqualTo(orderId);
        JsonNode env = new ObjectMapper().readTree(outbox.get(0).getPayload());
        assertThat(env.get("correlationId").asText()).isEqualTo(correlationId.toString());
        assertThat(env.get("payload").get("reserveIds")).hasSize(1);
    }

    @Test
    void handle_duplicateMessage_isIdempotent() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Reserve r = seedReserve(orderId, productId, 2);
        UUID messageId = UUID.randomUUID();
        String msg = envelope(messageId, UUID.randomUUID(), orderId, r.getId());

        handler.handle(msg);
        handler.handle(msg);

        List<OutboxEvent> outbox = outboxRepository.findAll();
        assertThat(outbox).hasSize(1);
        assertThat(processedMessageRepository.count()).isEqualTo(1);
    }
}