package com.ordersaga.notificationservice.service;

import com.ordersaga.notificationservice.AbstractKafkaIntegrationTest;
import com.ordersaga.notificationservice.dto.NotificationEvent;
import com.ordersaga.notificationservice.sender.NotificationSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@SpringBootTest
class NotificationConsumerKafkaIntegrationTest extends AbstractKafkaIntegrationTest {

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @MockitoBean
    NotificationSender sender;

    @Test
    void consume_orderCreated_callsSenderWithEvent() {
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "sagaId":"33333333-3333-3333-3333-333333333333",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"order.created","version":1,
                 "payload":{"customerId":"55555555-5555-5555-5555-555555555555","totalAmount":99.98,"items":[]}}
                """;

        kafkaTemplate.send("order.created", "44444444-4444-4444-4444-444444444444", msg);

        ArgumentCaptor<NotificationEvent> captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(sender, timeout(15000).times(1)).send(captor.capture());
        NotificationEvent e = captor.getValue();
        assertThat(e.eventType()).isEqualTo("order.created");
        assertThat(e.orderId()).isEqualTo("44444444-4444-4444-4444-444444444444");
        assertThat(e.correlationId()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(e.data()).containsEntry("customerId", "55555555-5555-5555-5555-555555555555");
    }
}