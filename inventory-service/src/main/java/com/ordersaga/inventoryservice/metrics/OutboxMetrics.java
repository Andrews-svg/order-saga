package com.ordersaga.inventoryservice.metrics;

import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

@Component
public class OutboxMetrics {

    static final String METRIC_NAME = "outbox_unpublished_count";

    private final MeterRegistry registry;
    private final OutboxEventRepository repository;

    public OutboxMetrics(MeterRegistry registry, OutboxEventRepository repository) {
        this.registry = registry;
        this.repository = repository;
    }

    @PostConstruct
    void register() {
        Gauge.builder(METRIC_NAME, repository, r -> (double) r.countByPublishedAtIsNull())
                .description("Number of unpublished outbox events")
                .register(registry);
    }
}