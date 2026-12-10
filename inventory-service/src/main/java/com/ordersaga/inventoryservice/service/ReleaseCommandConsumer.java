package com.ordersaga.inventoryservice.service;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ReleaseCommandConsumer {

    private final ReleaseCommandHandler handler;

    public ReleaseCommandConsumer(ReleaseCommandHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = "inventory.release.command", groupId = "inventory-service")
    public void onReleaseCommand(String message) {
        handler.handle(message);
    }
}