package com.scwms.fulfilment.dto;

import com.scwms.fulfilment.entity.CustomerOrderLine;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderLineResponse(
        UUID id,
        UUID itemId,
        String sku,
        String itemName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal
) {
    public static OrderLineResponse from(CustomerOrderLine line) {
        return new OrderLineResponse(
                line.getId(),
                line.getItemId(),
                line.getSku(),
                line.getItemName(),
                line.getQuantity(),
                line.getUnitPrice(),
                line.getLineTotal()
        );
    }
}