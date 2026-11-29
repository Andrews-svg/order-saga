package com.ordersaga.inventoryservice.repository;

import com.ordersaga.inventoryservice.domain.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface InventoryRepository extends JpaRepository<Inventory, UUID> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Inventory i SET i.availableQty = i.availableQty - :qty, i.reservedQty = i.reservedQty + :qty " +
           "WHERE i.productId = :pid AND i.availableQty >= :qty")
    int reserve(@Param("pid") UUID productId, @Param("qty") int quantity);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Inventory i SET i.availableQty = i.availableQty + :qty, i.reservedQty = i.reservedQty - :qty " +
           "WHERE i.productId = :pid AND i.reservedQty >= :qty")
    int release(@Param("pid") UUID productId, @Param("qty") int quantity);
}