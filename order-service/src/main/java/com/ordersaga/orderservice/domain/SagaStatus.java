package com.ordersaga.orderservice.domain;

public enum SagaStatus {
    STARTED,
    PRODUCT_CHECKED,
    RESERVED,
    COMPLETED,
    COMPENSATING,
    COMPENSATED,
    FAILED
}