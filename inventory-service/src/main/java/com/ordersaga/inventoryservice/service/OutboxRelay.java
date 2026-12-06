package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.OutboxEvent;
import com.ordersaga.inventoryservice.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final OutboxEventRepository repository;
    private final OutboxEventTxHelper txHelper;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxRelay(OutboxEventRepository repository,
                       OutboxEventTxHelper txHelper,
                       KafkaTemplate<String, String> kafkaTemplate) {
        this.repository = repository;
        this.txHelper = txHelper;
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishPending() {
        List<OutboxEvent> pending = repository.findByPublishedAtIsNullOrderByCreatedAtAsc();
        for (OutboxEvent event : pending) {
            publishOne(event);
        }
    }

    private void publishOne(OutboxEvent event) {
        try {
            kafkaTemplate.send(event.getEventType(), event.getAggregateId().toString(), event.getPayload())
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            try {
                txHelper.markPublished(event.getId());
            } catch (Exception ex) {
                log.warn("Outbox markPublished failed, event stays unpublished (at-least-once, consumer dedups): id={}, type={}",
                        event.getId(), event.getEventType(), ex);
            }
        } catch (Exception ex) {
            log.warn("Outbox publish failed, event stays unpublished for next tick: id={}, type={}, aggregateId={}",
                    event.getId(), event.getEventType(), event.getAggregateId(), ex);
        }
    }
}
