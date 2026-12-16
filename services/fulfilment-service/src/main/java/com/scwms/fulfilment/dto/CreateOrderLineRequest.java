package com.scwms.fulfilment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateOrderLineRequest(
        @NotNull(message = "Item ID is required")
        UUID itemId,

        @NotBlank(message = "SKU is required")
        @Size(max = 64, message = "SKU must not exceed 64 characters")
        String sku,

        @NotBlank(message = "Item name is required")
        @Size(max = 150, message = "Item name must not exceed 150 characters")
        String itemName,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
        BigDecimal unitPrice
) {
}