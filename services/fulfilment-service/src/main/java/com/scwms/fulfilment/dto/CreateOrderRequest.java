package com.scwms.fulfilment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(
        @NotBlank(message = "Order number is required")
        @Size(max = 40, message = "Order number must not exceed 40 characters")
        String orderNumber,

        @NotBlank(message = "Customer name is required")
        @Size(max = 150, message = "Customer name must not exceed 150 characters")
        String customerName,

        @Email(message = "Invalid customer email format")
        @Size(max = 150, message = "Customer email must not exceed 150 characters")
        String customerEmail,

        @NotBlank(message = "Shipping address is required")
        @Size(max = 500, message = "Shipping address must not exceed 500 characters")
        String shippingAddress,

        @NotNull(message = "Warehouse ID is required")
        UUID warehouseId,

        @Size(max = 500, message = "Notes must not exceed 500 characters")
        String notes,

        @NotEmpty(message = "Order must contain at least one line item")
        @Valid
        List<CreateOrderLineRequest> lines
) {
}