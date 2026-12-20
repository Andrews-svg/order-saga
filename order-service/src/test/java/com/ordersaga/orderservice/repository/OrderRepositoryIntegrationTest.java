package com.ordersaga.orderservice.repository;

import com.ordersaga.orderservice.AbstractIntegrationTest;
import com.ordersaga.orderservice.domain.Order;
import com.ordersaga.orderservice.domain.OrderItem;
import com.ordersaga.orderservice.domain.SagaState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.ordersaga.orderservice.domain.SagaStatus;

class OrderRepositoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OrderRepository orderRepository;

    @Autowired
    SagaStateRepository sagaStateRepository;

    private Order newOrder(String status) {
        Order o = new Order();
        o.setId(UUID.randomUUID());
        o.setCustomerId(UUID.randomUUID());
        o.setStatus(status);
        o.setTotalAmount(new BigDecimal("199.99"));

        OrderItem i1 = new OrderItem();
        i1.setId(UUID.randomUUID());
        i1.setOrder(o);
        i1.setProductId(UUID.randomUUID());
        i1.setQty(2);
        i1.setPrice(new BigDecimal("49.99"));

        OrderItem i2 = new OrderItem();
        i2.setId(UUID.randomUUID());
        i2.setOrder(o);
        i2.setProductId(UUID.randomUUID());
        i2.setQty(1);
        i2.setPrice(new BigDecimal("100.01"));

        o.getItems().add(i1);
        o.getItems().add(i2);
        return o;
    }

    @Test
    void save_persistsOrderWithItems_cascadeWorks() {
        Order saved = orderRepository.saveAndFlush(newOrder("CREATED"));

        Order reloaded = orderRepository.findById(saved.getId()).orElseThrow();

        assertThat(reloaded.getStatus()).isEqualTo("CREATED");
        assertThat(reloaded.getItems()).hasSize(2);
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(reloaded.getUpdatedAt()).isNotNull();
    }

    @Test
    void save_rejectsInvalidStatus_byCheckConstraint() {
        Order bad = newOrder("NOT_A_STATUS");

        assertThatThrownBy(() -> orderRepository.saveAndFlush(bad))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sagaState_saveAndFindByOrderId() {
        Order order = orderRepository.saveAndFlush(newOrder("CREATED"));

        SagaState s = new SagaState();
        s.setSagaId(UUID.randomUUID());
        s.setOrderId(order.getId());
        s.setStatus(SagaStatus.STARTED);
        s.setCurrentStep("CREATE_ORDER");
        s.setPayload("{}");
        sagaStateRepository.saveAndFlush(s);

        SagaState found = sagaStateRepository.findByOrderId(order.getId()).orElseThrow();
        assertThat(found.getStatus()).isEqualTo(SagaStatus.STARTED);
        assertThat(found.getCurrentStep()).isEqualTo("CREATE_ORDER");
        assertThat(found.getUpdatedAt()).isNotNull();
    }
}