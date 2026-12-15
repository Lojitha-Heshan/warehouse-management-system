package com.scwms.procurement.dto;

import com.scwms.procurement.domain.PurchaseOrderLine;

import java.math.BigDecimal;
import java.util.UUID;

public record PurchaseOrderLineResponse(
        UUID id,
        String sku,
        String productName,
        int orderedQty,
        int receivedQty,
        int remainingQty,
        BigDecimal unitPrice,
        BigDecimal lineTotal
) {
    public static PurchaseOrderLineResponse from(PurchaseOrderLine line) {
        return new PurchaseOrderLineResponse(
                line.getId(),
                line.getSku(),
                line.getProductName(),
                line.getOrderedQty(),
                line.getReceivedQty(),
                line.getRemainingQty(),
                line.getUnitPrice(),
                line.getLineTotal()
        );
    }
}