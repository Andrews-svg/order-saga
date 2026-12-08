package com.ordersaga.orderservice.web;

import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.dto.OrderResponse;
import com.ordersaga.orderservice.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @Valid @RequestBody OrderRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationIdHeader) {
        UUID correlationId = correlationIdHeader != null && !correlationIdHeader.isBlank()
                ? UUID.fromString(correlationIdHeader)
                : UUID.randomUUID();
        OrderResponse response = orderService.createOrder(request, correlationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}