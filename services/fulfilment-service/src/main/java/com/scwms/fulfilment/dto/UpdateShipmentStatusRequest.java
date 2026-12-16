package com.scwms.fulfilment.dto;

import com.scwms.fulfilment.domain.ShipmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateShipmentStatusRequest(
        @NotNull(message = "Shipment status is required")
        ShipmentStatus status
) {
}