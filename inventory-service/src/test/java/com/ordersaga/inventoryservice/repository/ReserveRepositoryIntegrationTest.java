package com.ordersaga.inventoryservice.repository;

import com.ordersaga.inventoryservice.AbstractIntegrationTest;
import com.ordersaga.inventoryservice.domain.Reserve;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReserveRepositoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    ReserveRepository repository;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    private Reserve reserve(UUID orderId, UUID productId, int qty, String status) {
        Reserve r = new Reserve();
        r.setId(UUID.randomUUID());
        r.setOrderId(orderId);
        r.setProductId(productId);
        r.setQty(qty);
        r.setStatus(status);
        return r;
    }

    @Test
    void saveAndFindByOrderId_returnsAllReservesForOrder() {
        UUID orderId = UUID.randomUUID();
        repository.saveAndFlush(reserve(orderId, UUID.randomUUID(), 2, "ACTIVE"));
        repository.saveAndFlush(reserve(orderId, UUID.randomUUID(), 3, "ACTIVE"));
        repository.saveAndFlush(reserve(UUID.randomUUID(), UUID.randomUUID(), 1, "ACTIVE"));

        List<Reserve> found = repository.findByOrderId(orderId);

        assertThat(found).hasSize(2);
        assertThat(found).allMatch(r -> "ACTIVE".equals(r.getStatus()));
        assertThat(found).allMatch(r -> r.getCreatedAt() != null);
    }

    @Test
    void save_rejectsInvalidStatus_byCheckConstraint() {
        Reserve bad = reserve(UUID.randomUUID(), UUID.randomUUID(), 1, "NOT_A_STATUS");

        assertThatThrownBy(() -> repository.saveAndFlush(bad))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}