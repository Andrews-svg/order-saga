package com.ordersaga.orderservice.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "recovery.enabled", havingValue = "true", matchIfMissing = true)
public class RecoveryScheduler {

    private final RecoveryHandler recoveryHandler;

    public RecoveryScheduler(RecoveryHandler recoveryHandler) {
        this.recoveryHandler = recoveryHandler;
    }

    @Scheduled(initialDelayString = "${recovery.initial-delay-ms:60000}",
               fixedDelayString = "${recovery.delay-ms:60000}")
    public void recover() {
        recoveryHandler.recoverStale();
    }
}