package com.ordersaga.notificationservice.sender;

import com.ordersaga.notificationservice.dto.NotificationEvent;

public interface NotificationSender {
    void send(NotificationEvent event);
}