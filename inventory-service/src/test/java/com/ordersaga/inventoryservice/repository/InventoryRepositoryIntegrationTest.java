package com.ordersaga.inventoryservice.repository;

import com.ordersaga.inventoryservice.AbstractIntegrationTest;
import com.ordersaga.inventoryservice.domain.Inventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class InventoryRepositoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    InventoryRepository repository;

    @BeforeEach
    void cleanUp() {
        repository.deleteAll();
    }

    @Test
    void contextLoads_flywayApplied_schemaValid() {
        assertThat(repository.count()).isZero();
    }

    @Test
    void saveAndFindInventory() {
        UUID productId = UUID.randomUUID();
        Inventory inventory = new Inventory();
        inventory.setProductId(productId);
        inventory.setAvailableQty(100);
        inventory.setReservedQty(0);

        repository.save(inventory);

        Inventory found = repository.findById(productId).orElseThrow();
        assertThat(found.getProductId()).isEqualTo(productId);
        assertThat(found.getAvailableQty()).isEqualTo(100);
        assertThat(found.getReservedQty()).isZero();
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isNotNull();
    }
}