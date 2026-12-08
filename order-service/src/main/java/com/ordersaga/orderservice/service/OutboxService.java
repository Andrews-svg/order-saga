package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.domain.OutboxEvent;
import com.ordersaga.orderservice.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class OutboxService {

    static final int VERSION = 1;

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void record(String eventType, UUID aggregateId, UUID sagaId, UUID correlationId, UUID orderId, Object payload) {
        Envelope envelope = new Envelope(
                UUID.randomUUID(),
                correlationId,
                sagaId,
                orderId,
                eventType,
                VERSION,
                OffsetDateTime.now(),
                payload
        );
        try {
            OutboxEvent event = new OutboxEvent();
            event.setId(UUID.randomUUID());
            event.setEventType(eventType);
            event.setAggregateId(aggregateId);
            event.setPayload(objectMapper.writeValueAsString(envelope));
            repository.save(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox envelope", e);
        }
    }

    public record Envelope(
            UUID messageId,
            UUID correlationId,
            UUID sagaId,
            UUID orderId,
            String eventType,
            int version,
            OffsetDateTime timestamp,
            Object payload
    ) {}
}