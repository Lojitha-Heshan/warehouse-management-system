package com.scwms.procurement.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record PurchaseOrderLineRequest(
        @NotBlank(message = "SKU is required")
        @Size(max = 64, message = "SKU must not exceed 64 characters")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "SKU may only contain letters, numbers, dots, hyphens, and underscores")
        String sku,

        @NotBlank(message = "Product name is required")
        @Size(max = 150, message = "Product name must not exceed 150 characters")
        String productName,

        @NotNull(message = "Ordered quantity is required")
        @Min(value = 1, message = "Ordered quantity must be at least 1")
        Integer orderedQty,

        @NotNull(message = "Unit price is required")
        @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Unit price must have at most 10 integer digits and 2 decimal places")
        BigDecimal unitPrice
) {
}