package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.domain.SagaStatus;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
public class RecoveryHandler {


    private static final Logger log = LoggerFactory.getLogger(RecoveryHandler.class);

    private final SagaStateRepository sagaStateRepository;
    private final OrderTxHelper txHelper;
    private final ObjectMapper objectMapper;
    private final long thresholdMinutes;

    public RecoveryHandler(SagaStateRepository sagaStateRepository,
                           OrderTxHelper txHelper,
                           ObjectMapper objectMapper,
                           @Value("${recovery.threshold-minutes:5}") long thresholdMinutes) {
        this.sagaStateRepository = sagaStateRepository;
        this.txHelper = txHelper;
        this.objectMapper = objectMapper;
        this.thresholdMinutes = thresholdMinutes;
    }

    public int recoverStale() {
        OffsetDateTime cutoff = OffsetDateTime.now().minusMinutes(thresholdMinutes);
        List<SagaState> stale = sagaStateRepository.findByStatusAndUpdatedAtBefore(SagaStatus.RESERVED, cutoff);
        int recovered = 0;
        for (SagaState saga : stale) {
            try {
                UUID correlationId = extractCorrelationId(saga.getPayload());
                txHelper.confirmOrder(saga.getSagaId(), saga.getOrderId(), correlationId);
                recovered++;
                log.info("Recovered stale saga: sagaId={}, orderId={}", saga.getSagaId(), saga.getOrderId());
            } catch (Exception ex) {
                log.warn("Recovery failed for saga: sagaId={}, orderId={}", saga.getSagaId(), saga.getOrderId(), ex);
            }
        }
        return recovered;
    }

    private UUID extractCorrelationId(String payload) {
        try {
            JsonNode node = objectMapper.readTree(payload);
            JsonNode cid = node.get("correlationId");
            return cid != null && !cid.isNull() ? UUID.fromString(cid.asText()) : UUID.randomUUID();
        } catch (Exception ex) {
            log.warn("Cannot parse saga payload for correlationId, generating new one", ex);
            return UUID.randomUUID();
        }
    }
}