package com.ordersaga.inventoryservice.service;

import com.ordersaga.inventoryservice.domain.Inventory;
import com.ordersaga.inventoryservice.dto.StockResponse;
import com.ordersaga.inventoryservice.exception.InsufficientStockException;
import com.ordersaga.inventoryservice.exception.StockNotFoundException;
import com.ordersaga.inventoryservice.repository.InventoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository repository;

    @Mock
    private OutboxService outbox;

    @InjectMocks
    private InventoryService service;

    private Inventory inventory(UUID productId, int available, int reserved) {
        Inventory i = new Inventory();
        i.setProductId(productId);
        i.setAvailableQty(available);
        i.setReservedQty(reserved);
        return i;
    }

    @Test
    void reserve_shouldIncreaseReserved_whenAvailableEnough() {
        UUID id = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        when(repository.reserve(id, 20)).thenReturn(1);
        when(repository.findById(id)).thenReturn(Optional.of(inventory(id, 70, 30)));

        StockResponse response = service.reserve(id, 20, correlationId);

        assertThat(response.totalQuantity()).isEqualTo(100);
        assertThat(response.reservedQuantity()).isEqualTo(30);
        assertThat(response.availableQuantity()).isEqualTo(70);
        verify(outbox).record(eq(InventoryService.EVENT_STOCK_RESERVED), eq(id), eq(correlationId), isNull(), any(StockResponse.class));
    }

    @Test
    void reserve_shouldThrow_whenInsufficient() {
        UUID id = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        when(repository.reserve(id, 10)).thenReturn(0);
        when(repository.findById(id)).thenReturn(Optional.of(inventory(id, 5, 95)));

        assertThatThrownBy(() -> service.reserve(id, 10, correlationId))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("available=5")
                .hasMessageContaining("requested=10");
    }

    @Test
    void reserve_shouldThrow_whenStockNotFound() {
        UUID id = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        when(repository.reserve(id, 1)).thenReturn(0);
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reserve(id, 1, correlationId))
                .isInstanceOf(StockNotFoundException.class);
    }

    @Test
    void release_shouldDecreaseReserved_whenEnoughReserved() {
        UUID id = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        when(repository.release(id, 20)).thenReturn(1);
        when(repository.findById(id)).thenReturn(Optional.of(inventory(id, 90, 10)));

        StockResponse response = service.release(id, 20, correlationId);

        assertThat(response.reservedQuantity()).isEqualTo(10);
        assertThat(response.availableQuantity()).isEqualTo(90);
        verify(outbox).record(eq(InventoryService.EVENT_STOCK_RELEASED), eq(id), eq(correlationId), isNull(), any(StockResponse.class));
    }

    @Test
    void release_shouldThrow_whenExceedsReserved() {
        UUID id = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        when(repository.release(id, 10)).thenReturn(0);
        when(repository.findById(id)).thenReturn(Optional.of(inventory(id, 95, 5)));

        assertThatThrownBy(() -> service.release(id, 10, correlationId))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("only 5 reserved");
    }

    @Test
    void get_shouldThrow_whenNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id))
                .isInstanceOf(StockNotFoundException.class);
    }

    @Test
    void setStock_shouldCreateNewStock_whenNotExists() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());
        when(repository.save(any(Inventory.class))).thenAnswer(inv -> inv.getArgument(0));

        StockResponse response = service.setStock(id, 50);

        assertThat(response.totalQuantity()).isEqualTo(50);
        assertThat(response.reservedQuantity()).isZero();
        assertThat(response.availableQuantity()).isEqualTo(50);
    }
}