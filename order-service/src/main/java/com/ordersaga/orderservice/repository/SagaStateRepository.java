package com.ordersaga.orderservice.repository;

import com.ordersaga.orderservice.domain.SagaState;
import com.ordersaga.orderservice.domain.SagaStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SagaStateRepository extends JpaRepository<SagaState, UUID> {

    Optional<SagaState> findByOrderId(UUID orderId);

    List<SagaState> findByStatusAndUpdatedAtBefore(SagaStatus status, OffsetDateTime cutoff);

    long countByStatus(SagaStatus status);
}