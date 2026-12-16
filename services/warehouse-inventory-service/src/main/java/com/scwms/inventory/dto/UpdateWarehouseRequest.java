package com.scwms.inventory.dto;

import com.scwms.inventory.domain.WarehouseStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateWarehouseRequest(
        @NotBlank(message = "Warehouse name is required")
        @Size(max = 150, message = "Warehouse name must not exceed 150 characters")
        String name,

        @NotBlank(message = "Location is required")
        @Size(max = 255, message = "Location must not exceed 255 characters")
        String location,

        @NotNull(message = "Capacity units is required")
        @Min(value = 0, message = "Capacity units cannot be negative")
        Integer capacityUnits,

        WarehouseStatus status
) {
}