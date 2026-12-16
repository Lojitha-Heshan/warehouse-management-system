package com.scwms.inventory.dto;

import com.scwms.inventory.domain.MovementType;
import com.scwms.inventory.entity.StockMovement;

import java.time.Instant;
import java.util.UUID;

public record StockMovementResponse(
        UUID id,
        String referenceNumber,
        UUID warehouseId,
        String warehouseCode,
        UUID itemId,
        String sku,
        String itemName,
        MovementType movementType,
        int quantity,
        int balanceAfter,
        String reason,
        String performedBy,
        Instant occurredAt
) {
    public static StockMovementResponse from(StockMovement sm) {
        return new StockMovementResponse(
                sm.getId(),
                sm.getReferenceNumber(),
                sm.getWarehouse().getId(),
                sm.getWarehouse().getCode(),
                sm.getItem().getId(),
                sm.getItem().getSku(),
                sm.getItem().getName(),
                sm.getMovementType(),
                sm.getQuantity(),
                sm.getBalanceAfter(),
                sm.getReason(),
                sm.getPerformedBy(),
                sm.getOccurredAt()
        );
    }
}