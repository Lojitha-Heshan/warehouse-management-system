package com.scwms.analytics.dto;

import com.scwms.analytics.entity.KpiSnapshot;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record KpiSnapshotResponse(
        UUID id,
        String snapshotLabel,
        int totalWarehouses,
        int activeSkus,
        int lowStockCount,
        BigDecimal totalStockValue,
        int openPurchaseOrders,
        int pendingCustomerOrders,
        int dispatchedOrders,
        String capturedBy,
        Instant capturedAt
) {
    public static KpiSnapshotResponse from(KpiSnapshot s) {
        return new KpiSnapshotResponse(
                s.getId(),
                s.getSnapshotLabel(),
                s.getTotalWarehouses(),
                s.getActiveSkus(),
                s.getLowStockCount(),
                s.getTotalStockValue(),
                s.getOpenPurchaseOrders(),
                s.getPendingCustomerOrders(),
                s.getDispatchedOrders(),
                s.getCapturedBy(),
                s.getCapturedAt()
        );
    }
}