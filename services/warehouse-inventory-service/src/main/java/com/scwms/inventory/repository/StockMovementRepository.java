package com.scwms.inventory.repository;

import com.scwms.inventory.entity.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {

    @EntityGraph(attributePaths = {"warehouse", "item"})
    Page<StockMovement> findByWarehouseIdOrderByOccurredAtDesc(UUID warehouseId, Pageable pageable);

    @EntityGraph(attributePaths = {"warehouse", "item"})
    Page<StockMovement> findAllByOrderByOccurredAtDesc(Pageable pageable);
}