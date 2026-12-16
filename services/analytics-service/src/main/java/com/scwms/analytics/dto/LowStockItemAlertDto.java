package com.scwms.analytics.dto;

public record LowStockItemAlertDto(
        String warehouseId,
        String warehouseCode,
        String itemId,
        String sku,
        String itemName,
        int availableQty,
        int reorderLevel
) {
}