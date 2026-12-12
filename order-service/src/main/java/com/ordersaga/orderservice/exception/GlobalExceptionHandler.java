package com.ordersaga.orderservice.exception;

import com.ordersaga.orderservice.client.InventoryClient;
import com.ordersaga.orderservice.client.ProductClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ProductClient.ProductNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleProductNotFound(ProductClient.ProductNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(Map.of("error", "product_not_found", "message", ex.getMessage()));
    }

    @ExceptionHandler(InventoryClient.PartialReserveException.class)
    public ResponseEntity<Map<String, Object>> handlePartialReserve(InventoryClient.PartialReserveException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                        "error", "inventory_unavailable",
                        "orderId", ex.getOrderId().toString(),
                        "reserveIds", ex.getReserveIds()));
    }

    @ExceptionHandler(ProductClient.ProductUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleProductUnavailable(ProductClient.ProductUnavailableException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "product_unavailable", "message", ex.getMessage()));
    }

    @ExceptionHandler(InventoryClient.InventoryUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleInventoryUnavailable(InventoryClient.InventoryUnavailableException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "inventory_unavailable", "message", ex.getMessage()));
    }
}
