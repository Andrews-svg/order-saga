package com.ordersaga.inventoryservice.repository;

import com.ordersaga.inventoryservice.domain.Reserve;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReserveRepository extends JpaRepository<Reserve, UUID> {

    List<Reserve> findByOrderId(UUID orderId);
}