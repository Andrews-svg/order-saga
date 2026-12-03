package com.ordersaga.orderservice.dto;

import java.util.UUID;

public record OrderResponse(UUID orderId, String status) {
}