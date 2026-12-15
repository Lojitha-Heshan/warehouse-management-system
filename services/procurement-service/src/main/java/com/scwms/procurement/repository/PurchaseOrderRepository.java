package com.scwms.procurement.repository;

import com.scwms.procurement.domain.PurchaseOrder;
import com.scwms.procurement.domain.PurchaseOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {

    boolean existsByPoNumberIgnoreCase(String poNumber);

    @Query("""
            SELECT DISTINCT po
            FROM PurchaseOrder po
            JOIN FETCH po.supplier
            LEFT JOIN FETCH po.lines
            WHERE po.id = :id
            """)
    Optional<PurchaseOrder> findDetailedById(@Param("id") UUID id);

    @Override
    @EntityGraph(attributePaths = {"supplier"})
    Page<PurchaseOrder> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"supplier"})
    Page<PurchaseOrder> findAllByStatus(PurchaseOrderStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"supplier"})
    Page<PurchaseOrder> findAllBySupplierId(UUID supplierId, Pageable pageable);
}