package com.ordersaga.inventoryservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.inventoryservice.domain.ProcessedMessage;
import com.ordersaga.inventoryservice.domain.Reserve;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import com.ordersaga.inventoryservice.repository.ProcessedMessageRepository;
import com.ordersaga.inventoryservice.repository.ReserveRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class ReleaseCommandHandler {

    static final String STATUS_ACTIVE = "ACTIVE";
    static final String STATUS_RELEASED = "RELEASED";
    static final String EVENT_RELEASED = "inventory.released";

    private static final Logger log = LoggerFactory.getLogger(ReleaseCommandHandler.class);

    private final ReserveRepository reserveRepository;
    private final InventoryRepository inventoryRepository;
    private final ProcessedMessageRepository processedMessageRepository;
    private final OutboxService outbox;
    private final ObjectMapper objectMapper;

    public ReleaseCommandHandler(ReserveRepository reserveRepository,
                                 InventoryRepository inventoryRepository,
                                 ProcessedMessageRepository processedMessageRepository,
                                 OutboxService outbox,
                                 ObjectMapper objectMapper) {
        this.reserveRepository = reserveRepository;
        this.inventoryRepository = inventoryRepository;
        this.processedMessageRepository = processedMessageRepository;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void handle(String message) {
        try {
            JsonNode envelope = objectMapper.readTree(message);
            UUID messageId = UUID.fromString(envelope.get("messageId").asText());
            UUID correlationId = UUID.fromString(envelope.get("correlationId").asText());
            MDC.put("correlationId", correlationId.toString());
            UUID orderId = UUID.fromString(envelope.get("orderId").asText());

            if (processedMessageRepository.existsById(messageId)) {
                log.info("ReleaseCommand already processed: messageId={}", messageId);
                return;
            }

            List<UUID> reserveIds = new ArrayList<>();
            envelope.get("payload").get("reserveIds").forEach(n -> reserveIds.add(UUID.fromString(n.asText())));

            List<UUID> released = new ArrayList<>();
            for (UUID reserveId : reserveIds) {
                Reserve reserve = reserveRepository.findById(reserveId).orElse(null);
                if (reserve == null || STATUS_RELEASED.equals(reserve.getStatus())) {
                    continue;
                }
                inventoryRepository.release(reserve.getProductId(), reserve.getQty());
                reserve.setStatus(STATUS_RELEASED);
                reserveRepository.save(reserve);
                released.add(reserveId);
            }

            outbox.record(EVENT_RELEASED, orderId, correlationId, orderId,
                    Map.of("reserveIds", released, "releasedAt", OffsetDateTime.now().toString()));

            ProcessedMessage processed = new ProcessedMessage();
            processed.setMessageId(messageId);
            processedMessageRepository.save(processed);

            log.info("ReleaseCommand processed: messageId={}, orderId={}, released={}", messageId, orderId, released.size());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to handle inventory.release.command: " + message, ex);
        } finally {
            MDC.remove("correlationId");
        }
    }
}