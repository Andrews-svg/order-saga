package com.ordersaga.orderservice.metrics;

import com.ordersaga.orderservice.domain.SagaStatus;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SagaMetricsTest {

    private SimpleMeterRegistry registry;
    private SagaStateRepository repository;
    private SagaMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        repository = mock(SagaStateRepository.class);
        metrics = new SagaMetrics(registry, repository);
    }

    @Test
    void register_registersGaugeForEveryStatusWithRepositoryValue() {
        Map<SagaStatus, Long> expected = Map.of(
                SagaStatus.STARTED, 1L,
                SagaStatus.PRODUCT_CHECKED, 2L,
                SagaStatus.RESERVED, 3L,
                SagaStatus.COMPLETED, 10L,
                SagaStatus.COMPENSATING, 4L,
                SagaStatus.COMPENSATED, 5L,
                SagaStatus.FAILED, 6L
        );
        expected.forEach((status, count) -> when(repository.countByStatus(status)).thenReturn(count));

        metrics.register();

        expected.forEach((status, count) -> {
            Gauge gauge = registry.find("saga_state_count").tag("status", status.name()).gauge();
            assertThat(gauge).as("gauge for %s", status).isNotNull();
            assertThat(gauge.value()).as("value for %s", status).isEqualTo((double) count);
        });
    }

    @Test
    void gaugeReflectsCurrentRepositoryValue() {
        when(repository.countByStatus(SagaStatus.STARTED)).thenReturn(1L);
        metrics.register();

        Gauge gauge = registry.find("saga_state_count").tag("status", "STARTED").gauge();
        assertThat(gauge.value()).isEqualTo(1.0);

        when(repository.countByStatus(SagaStatus.STARTED)).thenReturn(5L);
        assertThat(gauge.value()).isEqualTo(5.0);
    }
}