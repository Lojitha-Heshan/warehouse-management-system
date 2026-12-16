package com.scwms.inventory.repository;

import com.scwms.inventory.entity.StockBalance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockBalanceRepository extends JpaRepository<StockBalance, UUID> {

    @EntityGraph(attributePaths = {"warehouse", "item"})
    Optional<StockBalance> findByWarehouseIdAndItemId(UUID warehouseId, UUID itemId);

    @EntityGraph(attributePaths = {"warehouse", "item"})
    Page<StockBalance> findByWarehouseId(UUID warehouseId, Pageable pageable);

    @EntityGraph(attributePaths = {"warehouse", "item"})
    Page<StockBalance> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"warehouse", "item"})
    @Query("""
           SELECT sb FROM StockBalance sb
           WHERE (sb.onHandQty - sb.reservedQty) <= sb.item.reorderLevel
           """)
    List<StockBalance> findLowStockItems();
}