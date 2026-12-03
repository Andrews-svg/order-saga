package com.ordersaga.orderservice.exception;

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
}