package com.ordersaga.inventoryservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import com.ordersaga.inventoryservice.repository.ProcessedMessageRepository;
import com.ordersaga.inventoryservice.repository.ReserveRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReleaseCommandHandlerTest {

    @Mock
    private ReserveRepository reserveRepository;
    @Mock
    private InventoryRepository inventoryRepository;
    @Mock
    private ProcessedMessageRepository processedMessageRepository;
    @Mock
    private OutboxService outbox;

    private ReleaseCommandHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ReleaseCommandHandler(reserveRepository, inventoryRepository, processedMessageRepository, outbox, new ObjectMapper());
    }

    @Test
    void handle_setsMdcDuringOutboxRecord_andClearsAfter() {
        UUID messageId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String msg = """
                {"messageId":"11111111-1111-1111-1111-111111111111",
                 "correlationId":"22222222-2222-2222-2222-222222222222",
                 "orderId":"44444444-4444-4444-4444-444444444444",
                 "eventType":"inventory.release.command","version":1,
                 "payload":{"reserveIds":[]}}
                """;
        when(processedMessageRepository.existsById(messageId)).thenReturn(false);

        AtomicReference<String> mdcDuring = new AtomicReference<>();
        doAnswer(inv -> {
            mdcDuring.set(MDC.get("correlationId"));
            return null;
        }).when(outbox).record(any(), any(), any(), any(), any());

        handler.handle(msg);

        assertThat(mdcDuring.get()).isEqualTo("22222222-2222-2222-2222-222222222222");
        assertThat(MDC.get("correlationId")).isNull();
    }
}