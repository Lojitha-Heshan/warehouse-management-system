package com.scwms.procurement.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ReceivePurchaseOrderRequest(
        @Size(max = 64, message = "GRN reference number must not exceed 64 characters")
        String grnNumber,

        @Size(max = 500, message = "Notes must not exceed 500 characters")
        String notes,

        @NotEmpty(message = "At least one receipt line is required")
        @Valid
        List<ReceiveLine> lines
) {
    public record ReceiveLine(
            @NotBlank(message = "SKU is required")
            @Size(max = 64, message = "SKU must not exceed 64 characters")
            String sku,

            @NotNull(message = "Received quantity is required")
            @Min(value = 1, message = "Received quantity must be at least 1")
            Integer receivedQty
    ) {
    }
}