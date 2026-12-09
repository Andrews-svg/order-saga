package com.ordersaga.inventoryservice.web;

import com.ordersaga.inventoryservice.dto.ReleaseRequest;
import com.ordersaga.inventoryservice.dto.ReserveBatchRequest;
import com.ordersaga.inventoryservice.dto.ReserveBatchResponse;
import com.ordersaga.inventoryservice.service.ReserveBatchService;
import com.ordersaga.inventoryservice.dto.ReserveRequest;
import com.ordersaga.inventoryservice.dto.StockRequest;
import com.ordersaga.inventoryservice.dto.StockResponse;
import com.ordersaga.inventoryservice.service.IdempotencyService;
import com.ordersaga.inventoryservice.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/inventory")
public class StockController {

    private final InventoryService service;
    private final IdempotencyService idempotency;
    private final ReserveBatchService reserveBatchService;

    public StockController(InventoryService service, IdempotencyService idempotency,
                                ReserveBatchService reserveBatchService) {
        this.service = service;
        this.idempotency = idempotency;
        this.reserveBatchService = reserveBatchService;
    }

    @PutMapping("/{productId}")
    public StockResponse setStock(@PathVariable UUID productId, @Valid @RequestBody StockRequest request) {
        return service.setStock(productId, request.totalQuantity());
    }

    @PostMapping("/reserve")
    public StockResponse reserve(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationIdHeader,
            @Valid @RequestBody ReserveRequest request) {
        UUID correlationId = parseCorrelationId(correlationIdHeader);
        if (idempotencyKey == null) {
            return service.reserve(request.productId(), request.quantity(), correlationId);
        }
        return idempotency.execute(idempotencyKey, request, StockResponse.class,
                () -> service.reserve(request.productId(), request.quantity(), correlationId));
    }

    @PostMapping("/reserves")
    public ReserveBatchResponse reserveBatch(
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationIdHeader,
            @Valid @RequestBody ReserveBatchRequest request) {
        UUID correlationId = parseCorrelationId(correlationIdHeader);
        return reserveBatchService.reserveBatch(request, correlationId);
    }

    @PostMapping("/release")
    public StockResponse release(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationIdHeader,
            @Valid @RequestBody ReleaseRequest request) {
        UUID correlationId = parseCorrelationId(correlationIdHeader);
        if (idempotencyKey == null) {
            return service.release(request.productId(), request.quantity(), correlationId);
        }
        return idempotency.execute(idempotencyKey, request, StockResponse.class,
                () -> service.release(request.productId(), request.quantity(), correlationId));
    }

    @GetMapping("/{productId}")
    public StockResponse get(@PathVariable UUID productId) {
        return service.get(productId);
    }

    private UUID parseCorrelationId(String header) {
        return header != null && !header.isBlank() ? UUID.fromString(header) : UUID.randomUUID();
    }
}
