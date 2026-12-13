package com.ordersaga.notificationservice.sender;

import com.ordersaga.notificationservice.dto.NotificationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationSender.class);

    @Override
    public void send(NotificationEvent event) {
        log.info("NOTIFICATION {}: orderId={}, correlationId={}, data={}",
                event.eventType(), event.orderId(), event.correlationId(), event.data());
    }
}