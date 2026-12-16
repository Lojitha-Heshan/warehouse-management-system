package com.scwms.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateCatalogItemRequest(
        @NotBlank(message = "SKU is required")
        @Size(max = 64, message = "SKU must not exceed 64 characters")
        String sku,

        @NotBlank(message = "Item name is required")
        @Size(max = 150, message = "Item name must not exceed 150 characters")
        String name,

        String description,

        @Size(max = 80, message = "Category must not exceed 80 characters")
        String category,

        @Size(max = 20, message = "Unit of measure must not exceed 20 characters")
        String unitOfMeasure,

        @Min(value = 0, message = "Reorder level cannot be negative")
        Integer reorderLevel,

        @DecimalMin(value = "0.00", message = "Unit cost cannot be negative")
        BigDecimal unitCost
) {
}