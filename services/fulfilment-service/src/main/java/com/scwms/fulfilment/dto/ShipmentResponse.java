package com.scwms.fulfilment.dto;

import com.scwms.fulfilment.domain.ShipmentStatus;
import com.scwms.fulfilment.entity.Shipment;

import java.time.Instant;
import java.util.UUID;

public record ShipmentResponse(
        UUID id,
        String shipmentNumber,
        UUID orderId,
        String orderNumber,
        String customerName,
        String shippingAddress,
        String carrier,
        String trackingNumber,
        ShipmentStatus status,
        String dispatchedBy,
        Instant dispatchedAt,
        Instant deliveredAt
) {
    public static ShipmentResponse from(Shipment shipment) {
        return new ShipmentResponse(
                shipment.getId(),
                shipment.getShipmentNumber(),
                shipment.getOrder().getId(),
                shipment.getOrder().getOrderNumber(),
                shipment.getOrder().getCustomerName(),
                shipment.getOrder().getShippingAddress(),
                shipment.getCarrier(),
                shipment.getTrackingNumber(),
                shipment.getStatus(),
                shipment.getDispatchedBy(),
                shipment.getDispatchedAt(),
                shipment.getDeliveredAt()
        );
    }
}