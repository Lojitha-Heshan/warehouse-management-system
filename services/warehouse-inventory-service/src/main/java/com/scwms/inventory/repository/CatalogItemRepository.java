package com.scwms.inventory.repository;

import com.scwms.inventory.entity.CatalogItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CatalogItemRepository extends JpaRepository<CatalogItem, UUID> {
    boolean existsBySkuIgnoreCase(String sku);
    Optional<CatalogItem> findBySkuIgnoreCase(String sku);
    Page<CatalogItem> findByActiveTrue(Pageable pageable);
}