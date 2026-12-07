package com.ordersaga.orderservice.repository;

import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.OutboxEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxEventRepositoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OutboxEventRepository repository;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
    }

    @Test
    void contextLoads_flywayV1Applied_schemaValid() {
        assertThat(repository.count()).isZero();
    }

    private OutboxEvent event(String type, UUID aggregateId) {
        OutboxEvent e = new OutboxEvent();
        e.setId(UUID.randomUUID());
        e.setEventType(type);
        e.setAggregateId(aggregateId);
        e.setPayload("{\"orderId\":\"" + aggregateId + "\"}");
        return e;
    }

    @Test
    void saveAndFindUnpublished() {
        UUID aggregateId = UUID.randomUUID();
        repository.save(event("order.created", aggregateId));

        List<OutboxEvent> unpublished = repository.findByPublishedAtIsNullOrderByCreatedAtAsc();
        assertThat(unpublished).hasSize(1);
        OutboxEvent found = unpublished.get(0);
        assertThat(found.getId()).isNotNull();
        assertThat(found.getEventType()).isEqualTo("order.created");
        assertThat(found.getAggregateId()).isEqualTo(aggregateId);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getPublishedAt()).isNull();
    }

    @Test
    void publishedEvent_notReturnedByFindUnpublished() {
        UUID aggregateId = UUID.randomUUID();
        OutboxEvent unpublished = event("order.created", aggregateId);
        OutboxEvent published = event("order.cancelled", aggregateId);
        published.setPublishedAt(OffsetDateTime.now());
        repository.save(unpublished);
        repository.save(published);

        List<OutboxEvent> result = repository.findByPublishedAtIsNullOrderByCreatedAtAsc();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getEventType()).isEqualTo("order.created");
    }
}