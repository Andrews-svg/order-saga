package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelayUnitTest {

    @Mock
    private OutboxEventRepository repository;

    @Mock
    private OutboxEventTxHelper txHelper;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks
    private OutboxRelay relay;

    private OutboxEvent pending(UUID id, String type, UUID aggregateId, String payload) {
        OutboxEvent e = new OutboxEvent();
        ReflectionTestUtils.setField(e, "id", id);
        e.setEventType(type);
        e.setAggregateId(aggregateId);
        e.setPayload(payload);
        return e;
    }

    @Test
    void publishPending_sendsToKafkaAndMarksPublished() {
        UUID id = UUID.randomUUID();
        UUID aggId = UUID.randomUUID();
        OutboxEvent event = pending(id, "inventory.reserved", aggId, "{\"x\":1}");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc())
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(eq("inventory.reserved"), eq(aggId.toString()), eq("{\"x\":1}")))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));

        relay.publishPending();

        verify(kafkaTemplate).send(eq("inventory.reserved"), eq(aggId.toString()), eq("{\"x\":1}"));
        verify(txHelper).markPublished(id);
    }

    @Test
    void publishPending_skipsFailedAndContinues_whenSendThrows() {
        UUID failId = UUID.randomUUID();
        UUID okId = UUID.randomUUID();
        OutboxEvent failing = pending(failId, "inventory.reserved", UUID.randomUUID(), "{\"a\":1}");
        OutboxEvent ok = pending(okId, "inventory.released", UUID.randomUUID(), "{\"b\":2}");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc())
                .thenReturn(List.of(failing, ok));
        when(kafkaTemplate.send(eq("inventory.reserved"), anyString(), anyString()))
                .thenThrow(new RuntimeException("kafka down"));
        when(kafkaTemplate.send(eq("inventory.released"), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));

        relay.publishPending();

        verify(txHelper, never()).markPublished(failId);
        verify(txHelper).markPublished(okId);
    }

    @Test
    void publishPending_keepsUnpublished_whenSendFutureFails() {
        UUID id = UUID.randomUUID();
        OutboxEvent event = pending(id, "inventory.reserved", UUID.randomUUID(), "{\"x\":1}");
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc())
                .thenReturn(List.of(event));
        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("kafka async down"));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failed);

        relay.publishPending();

        verify(txHelper, never()).markPublished(id);
    }

    @Test
    void publishPending_noop_whenNoUnpublished() {
        when(repository.findByPublishedAtIsNullOrderByCreatedAtAsc())
                .thenReturn(List.of());

        relay.publishPending();

        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
        verify(txHelper, never()).markPublished(org.mockito.ArgumentMatchers.any());
    }
}