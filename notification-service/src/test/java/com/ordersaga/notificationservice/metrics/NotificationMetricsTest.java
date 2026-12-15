package com.ordersaga.notificationservice.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationMetricsTest {

    private SimpleMeterRegistry registry;
    private NotificationMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new NotificationMetrics(registry);
    }

    @Test
    void recordSent_incrementsCounterWithEventTypeTag() {
        metrics.recordSent("order.created");
        metrics.recordSent("order.created");
        metrics.recordSent("order.cancelled");

        Counter created = registry.find("notifications_sent_total").tag("event_type", "order.created").counter();
        Counter cancelled = registry.find("notifications_sent_total").tag("event_type", "order.cancelled").counter();

        assertThat(created).isNotNull();
        assertThat(created.count()).isEqualTo(2.0);
        assertThat(cancelled).isNotNull();
        assertThat(cancelled.count()).isEqualTo(1.0);
    }
}