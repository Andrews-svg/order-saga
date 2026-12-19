package com.ordersaga.notificationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.notificationservice.dto.NotificationEvent;
import com.ordersaga.notificationservice.sender.NotificationSender;
import com.ordersaga.notificationservice.metrics.NotificationMetrics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doAnswer;

@ExtendWith(MockitoExtension.class)
class OrderNotificationHandlerTest {

    @Mock
    private NotificationSender sender;

    @Mock
    private NotificationMetrics metrics;

    private OrderNotificationHandler handler;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        handler = new OrderNotificationHandler(sender, metrics, new ObjectMapper());
    }

    @Test
    void handle_orderCreated_sendsEventWithCustomerIdAndTotal() {
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "sagaId":"33333333-3333-3333-3333-333333333333",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"order.created","version":1,
                 "payload":{"customerId":"55555555-5555-5555-5555-555555555555","totalAmount":99.98,"items":[]}}
                """;

        handler.handle(msg);

        ArgumentCaptor<NotificationEvent> captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(sender).send(captor.capture());
        NotificationEvent e = captor.getValue();
        assertThat(e.eventType()).isEqualTo("order.created");
        assertThat(e.orderId()).isEqualTo("44444444-4444-4444-4444-444444444444");
        assertThat(e.correlationId()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(e.data()).containsEntry("customerId", "55555555-5555-5555-5555-555555555555");
        assertThat(e.data()).containsEntry("totalAmount", "99.98");
        verify(metrics).recordSent("order.created");
    }

    @Test
    void handle_orderCancelled_sendsEventWithReason() {
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"order.cancelled","version":1,
                 "payload":{"reason":"inventory_unavailable"}}
                """;

        handler.handle(msg);

        ArgumentCaptor<NotificationEvent> captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(sender).send(captor.capture());
        NotificationEvent e = captor.getValue();
        assertThat(e.eventType()).isEqualTo("order.cancelled");
        assertThat(e.data()).containsEntry("reason", "inventory_unavailable");
        verify(metrics).recordSent("order.cancelled");
    }

    @Test
    void handle_unknownEventType_doesNotSend() {
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"inventory.released","version":1,"payload":{}}
                """;

        handler.handle(msg);

        verify(sender, never()).send(org.mockito.ArgumentMatchers.any());
        verify(metrics, never()).recordSent(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void handle_setsMdcDuringSend_andClearsAfter() {
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"order.created","version":1,
                 "payload":{"customerId":"55555555-5555-5555-5555-555555555555","totalAmount":99.98,"items":[]}}
                """;

        AtomicReference<String> mdcDuringSend = new AtomicReference<>();
        doAnswer(inv -> {
            mdcDuringSend.set(MDC.get("correlationId"));
            return null;
        }).when(sender).send(org.mockito.ArgumentMatchers.any());

        handler.handle(msg);

        assertThat(mdcDuringSend.get()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(MDC.get("correlationId")).isNull();
    }
}