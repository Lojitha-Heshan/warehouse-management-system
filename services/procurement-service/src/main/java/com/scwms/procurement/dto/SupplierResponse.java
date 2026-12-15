package com.scwms.procurement.dto;

import com.scwms.procurement.domain.Supplier;
import com.scwms.procurement.domain.SupplierStatus;

import java.time.Instant;
import java.util.UUID;

public record SupplierResponse(
        UUID id,
        String code,
        String name,
        String contactEmail,
        String phone,
        String address,
        SupplierStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static SupplierResponse from(Supplier supplier) {
        return new SupplierResponse(
                supplier.getId(),
                supplier.getCode(),
                supplier.getName(),
                supplier.getContactEmail(),
                supplier.getPhone(),
                supplier.getAddress(),
                supplier.getStatus(),
                supplier.getCreatedAt(),
                supplier.getUpdatedAt()
        );
    }
}