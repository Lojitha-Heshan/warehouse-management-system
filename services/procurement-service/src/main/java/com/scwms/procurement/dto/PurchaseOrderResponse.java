package com.scwms.procurement.dto;

import com.scwms.procurement.domain.PurchaseOrder;
import com.scwms.procurement.domain.PurchaseOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PurchaseOrderResponse(
        UUID id,
        String poNumber,
        UUID supplierId,
        String supplierCode,
        String supplierName,
        UUID warehouseId,
        PurchaseOrderStatus status,
        LocalDate expectedDeliveryDate,
        BigDecimal totalAmount,
        String currency,
        String notes,
        String createdBy,
        String approvedBy,
        Instant createdAt,
        Instant updatedAt,
        Long version,
        List<PurchaseOrderLineResponse> lines
) {
    public static PurchaseOrderResponse from(PurchaseOrder po) {
        List<PurchaseOrderLineResponse> lineResponses = po.getLines().stream()
                .map(PurchaseOrderLineResponse::from)
                .toList();

        return new PurchaseOrderResponse(
                po.getId(),
                po.getPoNumber(),
                po.getSupplier().getId(),
                po.getSupplier().getCode(),
                po.getSupplier().getName(),
                po.getWarehouseId(),
                po.getStatus(),
                po.getExpectedDeliveryDate(),
                po.getTotalAmount(),
                po.getCurrency(),
                po.getNotes(),
                po.getCreatedBy(),
                po.getApprovedBy(),
                po.getCreatedAt(),
                po.getUpdatedAt(),
                po.getVersion(),
                lineResponses
        );
    }

    public static PurchaseOrderResponse summaryFrom(PurchaseOrder po) {
        return new PurchaseOrderResponse(
                po.getId(),
                po.getPoNumber(),
                po.getSupplier().getId(),
                po.getSupplier().getCode(),
                po.getSupplier().getName(),
                po.getWarehouseId(),
                po.getStatus(),
                po.getExpectedDeliveryDate(),
                po.getTotalAmount(),
                po.getCurrency(),
                po.getNotes(),
                po.getCreatedBy(),
                po.getApprovedBy(),
                po.getCreatedAt(),
                po.getUpdatedAt(),
                po.getVersion(),
                List.of()
        );
    }
}