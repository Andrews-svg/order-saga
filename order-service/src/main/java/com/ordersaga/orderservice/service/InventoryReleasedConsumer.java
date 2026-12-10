package com.ordersaga.orderservice.service;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryReleasedConsumer {

    private final InventoryReleasedHandler handler;

    public InventoryReleasedConsumer(InventoryReleasedHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = "inventory.released", groupId = "order-service")
    public void onInventoryReleased(String message) {
        handler.handle(message);
    }
}