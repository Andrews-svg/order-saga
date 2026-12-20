package com.ordersaga.orderservice.metrics;

import com.ordersaga.orderservice.domain.SagaStatus;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

@Component
public class SagaMetrics {

    static final String METRIC_NAME = "saga_state_count";

    private final MeterRegistry registry;
    private final SagaStateRepository repository;

    public SagaMetrics(MeterRegistry registry, SagaStateRepository repository) {
        this.registry = registry;
        this.repository = repository;
    }

    @PostConstruct
    void register() {
        for (SagaStatus status : SagaStatus.values()) {
            Gauge.builder(METRIC_NAME, repository, r -> (double) r.countByStatus(status))
                    .description("Number of sagas in a given status")
                    .tag("status", status.name())
                    .register(registry);
        }
    }
}