package com.ordersaga.notificationservice.dto;

import java.util.Map;

public record NotificationEvent(
        String eventType,
        String orderId,
        String correlationId,
        Map<String, Object> data
) {}