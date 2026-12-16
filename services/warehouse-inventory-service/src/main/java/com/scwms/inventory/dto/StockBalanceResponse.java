package com.scwms.inventory.dto;

import com.scwms.inventory.entity.StockBalance;

import java.time.Instant;
import java.util.UUID;

public record StockBalanceResponse(
        UUID id,
        UUID warehouseId,
        String warehouseCode,
        String warehouseName,
        UUID itemId,
        String sku,
        String itemName,
        int onHandQty,
        int reservedQty,
        int availableQty,
        int reorderLevel,
        boolean lowStock,
        Instant updatedAt
) {
    public static StockBalanceResponse from(StockBalance sb) {
        int available = sb.getAvailableQty();
        int reorder = sb.getItem().getReorderLevel();
        return new StockBalanceResponse(
                sb.getId(),
                sb.getWarehouse().getId(),
                sb.getWarehouse().getCode(),
                sb.getWarehouse().getName(),
                sb.getItem().getId(),
                sb.getItem().getSku(),
                sb.getItem().getName(),
                sb.getOnHandQty(),
                sb.getReservedQty(),
                available,
                reorder,
                available <= reorder,
                sb.getUpdatedAt()
        );
    }
}