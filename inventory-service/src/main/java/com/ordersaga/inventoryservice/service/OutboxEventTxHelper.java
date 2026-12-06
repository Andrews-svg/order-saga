package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Component
public class OutboxEventTxHelper {

    private final OutboxEventRepository repository;

    public OutboxEventTxHelper(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void markPublished(UUID id) {
        OutboxEvent event = repository.findById(id).orElseThrow();
        event.setPublishedAt(OffsetDateTime.now());
        repository.save(event);
    }
}