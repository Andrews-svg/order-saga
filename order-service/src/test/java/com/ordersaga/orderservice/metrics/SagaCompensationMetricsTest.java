package com.ordersaga.orderservice.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SagaCompensationMetricsTest {

    private SimpleMeterRegistry registry;
    private SagaCompensationMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new SagaCompensationMetrics(registry);
    }

    @Test
    void recordCompensation_incrementsCounterWithReasonTag() {
        metrics.recordCompensation("partial_reserve");
        metrics.recordCompensation("partial_reserve");
        metrics.recordCompensation("inventory_unavailable");

        Counter partial = registry.find("saga_compensations_total").tag("reason", "partial_reserve").counter();
        Counter unavailable = registry.find("saga_compensations_total").tag("reason", "inventory_unavailable").counter();

        assertThat(partial).isNotNull();
        assertThat(partial.count()).isEqualTo(2.0);
        assertThat(unavailable).isNotNull();
        assertThat(unavailable.count()).isEqualTo(1.0);
    }
}