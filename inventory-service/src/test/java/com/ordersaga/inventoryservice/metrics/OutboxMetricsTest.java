package com.ordersaga.inventoryservice.metrics;

import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxMetricsTest {

    private SimpleMeterRegistry registry;
    private OutboxEventRepository repository;
    private OutboxMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        repository = mock(OutboxEventRepository.class);
        metrics = new OutboxMetrics(registry, repository);
    }

    @Test
    void register_registersGaugeWithRepositoryValue() {
        when(repository.countByPublishedAtIsNull()).thenReturn(3L);

        metrics.register();

        Gauge gauge = registry.find("outbox_unpublished_count").gauge();
        assertThat(gauge).isNotNull();
        assertThat(gauge.value()).isEqualTo(3.0);
    }

    @Test
    void gaugeReflectsCurrentRepositoryValue() {
        when(repository.countByPublishedAtIsNull()).thenReturn(1L);
        metrics.register();

        assertThat(registry.find("outbox_unpublished_count").gauge().value()).isEqualTo(1.0);

        when(repository.countByPublishedAtIsNull()).thenReturn(7L);
        assertThat(registry.find("outbox_unpublished_count").gauge().value()).isEqualTo(7.0);
    }
}