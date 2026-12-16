package com.scwms.inventory.repository;

import com.scwms.inventory.domain.WarehouseStatus;
import com.scwms.inventory.entity.Warehouse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {
    boolean existsByCodeIgnoreCase(String code);
    Optional<Warehouse> findByCodeIgnoreCase(String code);
    Page<Warehouse> findByStatus(WarehouseStatus status, Pageable pageable);
}