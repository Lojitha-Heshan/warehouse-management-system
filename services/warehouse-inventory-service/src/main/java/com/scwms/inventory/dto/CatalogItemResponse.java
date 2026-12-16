package com.scwms.inventory.dto;

import com.scwms.inventory.entity.CatalogItem;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CatalogItemResponse(
        UUID id,
        String sku,
        String name,
        String description,
        String category,
        String unitOfMeasure,
        Integer reorderLevel,
        BigDecimal unitCost,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static CatalogItemResponse from(CatalogItem item) {
        return new CatalogItemResponse(
                item.getId(),
                item.getSku(),
                item.getName(),
                item.getDescription(),
                item.getCategory(),
                item.getUnitOfMeasure(),
                item.getReorderLevel(),
                item.getUnitCost(),
                item.isActive(),
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }
}