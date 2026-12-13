package com.ordersaga.notificationservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.notificationservice.dto.NotificationEvent;
import com.ordersaga.notificationservice.sender.NotificationSender;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
public class OrderNotificationHandler {

    private final NotificationSender sender;
    private final ObjectMapper objectMapper;

    public OrderNotificationHandler(NotificationSender sender, ObjectMapper objectMapper) {
        this.sender = sender;
        this.objectMapper = objectMapper;
    }

    public void handle(String message) {
        try {
            JsonNode envelope = objectMapper.readTree(message);
            String eventType = envelope.get("eventType").asText();
            String orderId = envelope.get("orderId").asText();
            String correlationId = envelope.get("correlationId").asText();
            JsonNode payload = envelope.get("payload");

            Map<String, Object> data = new HashMap<>();
            if ("order.created".equals(eventType)) {
                data.put("customerId", payload.get("customerId").asText());
                data.put("totalAmount", payload.get("totalAmount").asText());
            } else if ("order.cancelled".equals(eventType)) {
                data.put("reason", payload.has("reason") ? payload.get("reason").asText() : "unknown");
            } else {
                return;
            }

            sender.send(new NotificationEvent(eventType, orderId, correlationId, data));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to handle notification message: " + message, ex);
        }
    }
}