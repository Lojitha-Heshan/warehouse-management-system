package com.scwms.inventory.dto;

import com.scwms.inventory.domain.MovementType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record RecordStockMovementRequest(
        @NotBlank(message = "Reference number is required")
        @Size(max = 64, message = "Reference number must not exceed 64 characters")
        String referenceNumber,

        @NotNull(message = "Warehouse ID is required")
        UUID warehouseId,

        @NotNull(message = "Item ID is required")
        UUID itemId,

        @NotNull(message = "Movement type is required")
        MovementType movementType,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        Integer quantity,

        Boolean fromReserved,

        @Size(max = 500, message = "Reason must not exceed 500 characters")
        String reason
) {
}