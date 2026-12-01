package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.AbstractIntegrationTest;
import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

class OutboxRelayRollbackIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OutboxRelay relay;

    @MockitoSpyBean
    OutboxEventRepository repository;

    @MockitoBean
    KafkaTemplate<String, String> kafkaTemplate;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));
    }

    private OutboxEvent pendingEvent(String type) {
        OutboxEvent event = new OutboxEvent();
        event.setEventType(type);
        event.setAggregateId(UUID.randomUUID());
        event.setPayload("{\"test\":true}");
        event.setStatus("PENDING");
        return repository.save(event);
    }

    @Test
    void publishPending_failureOnOneEventSave_doesNotAbortRemaining() throws Exception {
        OutboxEvent ok1 = pendingEvent("inventory.reserved");
        Thread.sleep(5);
        OutboxEvent bad = pendingEvent("inventory.released");
        Thread.sleep(5);
        OutboxEvent ok2 = pendingEvent("inventory.reserved");

        when(kafkaTemplate.send(eq("inventory.released"), anyString(), anyString()))
                .thenThrow(new RuntimeException("kafka down"));
        doThrow(new RuntimeException("boom on markFailed"))
                .when(repository).save(argThat(e ->
                        e != null
                                && "inventory.released".equals(e.getEventType())
                                && OutboxRelay.STATUS_FAILED.equals(e.getStatus())));

        relay.publishPending();

        OutboxEvent reloaded1 = repository.findById(ok1.getId()).orElseThrow();
        OutboxEvent reloaded2 = repository.findById(ok2.getId()).orElseThrow();
        assertThat(reloaded1.getStatus()).isEqualTo(OutboxRelay.STATUS_SENT);
        assertThat(reloaded2.getStatus()).isEqualTo(OutboxRelay.STATUS_SENT);
    }
}