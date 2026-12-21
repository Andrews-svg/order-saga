package com.ordersaga.orderservice.service;

import com.ordersaga.orderservice.client.InventoryClient;
import com.ordersaga.orderservice.client.ProductClient;
import com.ordersaga.orderservice.dto.OrderRequest;
import com.ordersaga.orderservice.dto.OrderResponse;
import com.ordersaga.orderservice.metrics.SagaCompensationMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderTxHelper txHelper;
    @Mock
    private ProductClient productClient;
    @Mock
    private InventoryClient inventoryClient;
    @Mock
    private SagaCompensationMetrics compensationMetrics;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(txHelper, productClient, inventoryClient, compensationMetrics);
    }

    private OrderRequest request(UUID productId) {
        return new OrderRequest(UUID.randomUUID(),
                List.of(new OrderRequest.Item(productId, 1, BigDecimal.valueOf(10.0))));
    }

    @Test
    void createOrder_partialReserve_recordsCompensationAndRethrows() {
        UUID orderId = UUID.randomUUID();
        UUID sagaId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID reserveId = UUID.randomUUID();
        OrderRequest req = request(productId);
        when(txHelper.createOrderAndSaga(req, correlationId))
                .thenReturn(new OrderTxHelper.Created(orderId, sagaId));
        when(productClient.getProduct(productId))
                .thenReturn(new ProductClient.ProductInfo(productId, "p", BigDecimal.TEN));
        when(inventoryClient.reserve(eq(orderId), anyList(), eq(correlationId)))
                .thenThrow(new InventoryClient.PartialReserveException(orderId, List.of(reserveId)));

        assertThatThrownBy(() -> service.createOrder(req, correlationId))
                .isInstanceOf(InventoryClient.PartialReserveException.class);

        verify(compensationMetrics).recordCompensation("partial_reserve");
        verify(txHelper).markCompensating(sagaId, List.of(reserveId), correlationId);
    }

    @Test
    void createOrder_inventoryUnavailable_recordsCompensationAndRethrows() {
        UUID orderId = UUID.randomUUID();
        UUID sagaId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        OrderRequest req = request(productId);
        when(txHelper.createOrderAndSaga(req, correlationId))
                .thenReturn(new OrderTxHelper.Created(orderId, sagaId));
        when(productClient.getProduct(productId))
                .thenReturn(new ProductClient.ProductInfo(productId, "p", BigDecimal.TEN));
        when(inventoryClient.reserve(eq(orderId), anyList(), eq(correlationId)))
                .thenThrow(new InventoryClient.InventoryUnavailableException(orderId, new RuntimeException("timeout")));

        assertThatThrownBy(() -> service.createOrder(req, correlationId))
                .isInstanceOf(InventoryClient.InventoryUnavailableException.class);

        verify(compensationMetrics).recordCompensation("inventory_unavailable");
        verify(txHelper).markCompensating(sagaId, List.of(), correlationId);
    }

    @Test
    void createOrder_happyPath_doesNotRecordCompensation() {
        UUID orderId = UUID.randomUUID();
        UUID sagaId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        UUID reserveId = UUID.randomUUID();
        OrderRequest req = request(productId);
        when(txHelper.createOrderAndSaga(req, correlationId))
                .thenReturn(new OrderTxHelper.Created(orderId, sagaId));
        when(productClient.getProduct(productId))
                .thenReturn(new ProductClient.ProductInfo(productId, "p", BigDecimal.TEN));
        when(inventoryClient.reserve(eq(orderId), anyList(), eq(correlationId)))
                .thenReturn(new InventoryClient.ReserveResult(orderId, List.of(reserveId)));

        OrderResponse response = service.createOrder(req, correlationId);

        assertThat(response.orderId()).isEqualTo(orderId);
        verify(compensationMetrics, never()).recordCompensation(anyString());
    }
}