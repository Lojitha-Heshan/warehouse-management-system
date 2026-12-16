package com.scwms.analytics.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SupplyChainOverviewResponse(
        int totalWarehouses,
        int activeSkus,
        int lowStockCount,
        BigDecimal totalStockValue,
        int openPurchaseOrders,
        int pendingCustomerOrders,
        int dispatchedOrders,
        long openOperationalAlerts,
        List<LowStockItemAlertDto> lowStockItems,
        List<String> degradedServices,
        Instant generatedAt
) {
}