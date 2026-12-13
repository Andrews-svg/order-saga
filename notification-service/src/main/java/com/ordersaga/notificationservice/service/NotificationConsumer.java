package com.ordersaga.notificationservice.service;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationConsumer {

    private final OrderNotificationHandler handler;

    public NotificationConsumer(OrderNotificationHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = {"order.created", "order.cancelled"}, groupId = "notification-service")
    public void onOrderEvent(String message) {
        handler.handle(message);
    }
}