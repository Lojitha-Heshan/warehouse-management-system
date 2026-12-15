package com.scwms.procurement.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreatePurchaseOrderRequest(
        @NotBlank(message = "PO number is required")
        @Size(max = 40, message = "PO number must not exceed 40 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "PO number may only contain letters, numbers, hyphens, and underscores")
        String poNumber,

        @NotNull(message = "Supplier ID is required")
        UUID supplierId,

        @NotNull(message = "Warehouse ID is required")
        UUID warehouseId,

        @FutureOrPresent(message = "Expected delivery date cannot be in the past")
        LocalDate expectedDeliveryDate,

        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a 3-letter ISO code (e.g., USD)")
        String currency,

        @Size(max = 2000, message = "Notes must not exceed 2000 characters")
        String notes,

        @NotEmpty(message = "Purchase order must contain at least one line item")
        @Valid
        List<PurchaseOrderLineRequest> lines
) {
}