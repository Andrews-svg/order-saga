package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Component
public class OutboxEventTxHelper {

    private final OutboxEventRepository repository;

    public OutboxEventTxHelper(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void markSent(Long id) {
        OutboxEvent event = repository.findById(id).orElseThrow();
        event.setStatus(OutboxRelay.STATUS_SENT);
        event.setSentAt(OffsetDateTime.now());
        repository.save(event);
    }

    @Transactional
    public void markFailed(Long id) {
        OutboxEvent event = repository.findById(id).orElseThrow();
        event.setStatus(OutboxRelay.STATUS_FAILED);
        repository.save(event);
    }
}