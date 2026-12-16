package com.scwms.fulfilment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DispatchOrderRequest(
        @NotBlank(message = "Shipment number is required")
        @Size(max = 40, message = "Shipment number must not exceed 40 characters")
        String shipmentNumber,

        @NotBlank(message = "Carrier name is required")
        @Size(max = 100, message = "Carrier name must not exceed 100 characters")
        String carrier,

        @NotBlank(message = "Tracking number is required")
        @Size(max = 100, message = "Tracking number must not exceed 100 characters")
        String trackingNumber
) {
}