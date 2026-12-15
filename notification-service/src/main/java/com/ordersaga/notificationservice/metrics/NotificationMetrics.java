package com.ordersaga.notificationservice.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class NotificationMetrics {

    static final String METRIC_NAME = "notifications_sent_total";

    private final MeterRegistry registry;

    public NotificationMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordSent(String eventType) {
        Counter.builder(METRIC_NAME)
                .description("Total notifications sent")
                .tag("event_type", eventType)
                .register(registry)
                .increment();
    }
}