package com.ordersaga.inventoryservice.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler {

    private final OutboxRelay outboxRelay;

    public OutboxRelayScheduler(OutboxRelay outboxRelay) {
        this.outboxRelay = outboxRelay;
    }

    @Scheduled(initialDelayString = "${outbox.relay.initial-delay-ms:0}",
               fixedDelayString = "${outbox.relay.delay-ms:5000}")
    public void publishPending() {
        outboxRelay.publishPending();
    }
}