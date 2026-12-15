package com.scwms.procurement.repository;

import com.scwms.procurement.domain.Supplier;
import com.scwms.procurement.domain.SupplierStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {

    Optional<Supplier> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    Page<Supplier> findAllByStatus(SupplierStatus status, Pageable pageable);
}