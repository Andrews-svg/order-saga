package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.repository.ProcessedMessageRepository;
import com.ordersaga.orderservice.repository.SagaStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryReleasedHandlerTest {

    @Mock
    private SagaStateRepository sagaStateRepository;
    @Mock
    private ProcessedMessageRepository processedMessageRepository;
    @Mock
    private OrderTxHelper txHelper;

    private InventoryReleasedHandler handler;

    @BeforeEach
    void setUp() {
        handler = new InventoryReleasedHandler(sagaStateRepository, processedMessageRepository, txHelper, new ObjectMapper());
    }

    @Test
    void handle_setsMdcDuringMarkCompensated_andClearsAfter() {
        UUID messageId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID orderId = UUID.fromString("44444444-4444-4444-4444-444444444444");
        UUID sagaId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"inventory.released","version":1,"payload":{}}
                """;

        SagaState saga = new SagaState();
        saga.setSagaId(sagaId);
        saga.setOrderId(orderId);
        when(processedMessageRepository.existsById(messageId)).thenReturn(false);
        when(sagaStateRepository.findByOrderId(orderId)).thenReturn(Optional.of(saga));

        AtomicReference<String> mdcDuring = new AtomicReference<>();
        doAnswer(inv -> {
            mdcDuring.set(MDC.get("correlationId"));
            return null;
        }).when(txHelper).markCompensated(any(), any(), any());

        handler.handle(msg);

        assertThat(mdcDuring.get()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void handle_alreadyProcessed_clearsMdcAfter() {
        UUID messageId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"inventory.released","version":1,"payload":{}}
                """;
        when(processedMessageRepository.existsById(messageId)).thenReturn(true);

        handler.handle(msg);

        assertThat(MDC.get("correlationId")).isNull();
    }
}