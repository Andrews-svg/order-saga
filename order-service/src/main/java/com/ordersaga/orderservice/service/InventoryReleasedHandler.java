package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.domain.ProcessedMessage;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.ProcessedMessageRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InventoryReleasedHandler {

    private static final Logger log = LoggerFactory.getLogger(InventoryReleasedHandler.class);

    private final SagaStateRepository sagaStateRepository;
    private final ProcessedMessageRepository processedMessageRepository;
    private final OrderTxHelper txHelper;
    private final ObjectMapper objectMapper;

    public InventoryReleasedHandler(SagaStateRepository sagaStateRepository,
                                    ProcessedMessageRepository processedMessageRepository,
                                    OrderTxHelper txHelper,
                                    ObjectMapper objectMapper) {
        this.sagaStateRepository = sagaStateRepository;
        this.processedMessageRepository = processedMessageRepository;
        this.txHelper = txHelper;
        this.objectMapper = objectMapper;
    }

    public void handle(String message) {
        try {
            JsonNode envelope = objectMapper.readTree(message);
            UUID messageId = UUID.fromString(envelope.get("messageId").asText());
            UUID correlationId = UUID.fromString(envelope.get("correlationId").asText());
            MDC.put("correlationId", correlationId.toString());
            UUID orderId = UUID.fromString(envelope.get("orderId").asText());

            if (processedMessageRepository.existsById(messageId)) {
                log.info("InventoryReleased already processed: messageId={}", messageId);
                return;
            }

            SagaState saga = sagaStateRepository.findByOrderId(orderId).orElseThrow();
            txHelper.markCompensated(saga.getSagaId(), orderId, correlationId);

            ProcessedMessage processed = new ProcessedMessage();
            processed.setMessageId(messageId);
            processedMessageRepository.save(processed);

            log.info("InventoryReleased processed: messageId={}, orderId={}", messageId, orderId);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to handle inventory.released: " + message, ex);
        } finally {
            MDC.remove("correlationId");
        }
    }
}