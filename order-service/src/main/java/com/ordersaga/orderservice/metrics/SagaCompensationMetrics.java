package com.ordersaga.orderservice.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class SagaCompensationMetrics {

    static final String METRIC_NAME = "saga_compensations_total";

    private final MeterRegistry registry;

    public SagaCompensationMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordCompensation(String reason) {
        Counter.builder(METRIC_NAME)
                .description("Total saga compensations")
                .tag("reason", reason)
                .register(registry)
                .increment();
    }
}