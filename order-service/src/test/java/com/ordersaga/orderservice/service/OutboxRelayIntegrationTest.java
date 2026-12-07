package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.OutboxEvent;
import com.ordersaga.orderservice.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class OutboxRelayIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OutboxRelay relay;

    @Autowired
    OutboxEventRepository repository;

    @MockitoBean
    KafkaTemplate<String, String> kafkaTemplate;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));
    }

    private OutboxEvent event(String type) {
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setEventType(type);
        event.setAggregateId(UUID.randomUUID());
        event.setPayload("{\"test\":true}");
        return repository.save(event);
    }

    @Test
    void publishPending_marksUnpublishedAsPublished() {
        event("order.created");
        event("order.cancelled");

        relay.publishPending();

        List<OutboxEvent> all = repository.findAll();
        assertThat(all).hasSize(2);
        assertThat(all).allMatch(e -> e.getPublishedAt() != null);
        assertThat(repository.findByPublishedAtIsNullOrderByCreatedAtAsc()).isEmpty();
    }

    @Test
    void publishPending_skipsAlreadyPublished() {
        OutboxEvent published = event("order.created");
        published.setPublishedAt(OffsetDateTime.now());
        repository.save(published);
        event("order.cancelled");

        relay.publishPending();

        assertThat(repository.findByPublishedAtIsNullOrderByCreatedAtAsc()).isEmpty();
        assertThat(repository.findAll()).hasSize(2);
    }

    @Test
    void publishPending_noop_whenNoUnpublished() {
        relay.publishPending();

        assertThat(repository.findAll()).isEmpty();
    }
}