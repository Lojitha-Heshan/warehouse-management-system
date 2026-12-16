package com.scwms.analytics.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "kpi_snapshots")
public class KpiSnapshot {

    @Id
    private UUID id;

    @Column(name = "snapshot_label", nullable = false, length = 100)
    private String snapshotLabel;

    @Column(name = "total_warehouses", nullable = false)
    private int totalWarehouses;

    @Column(name = "active_skus", nullable = false)
    private int activeSkus;

    @Column(name = "low_stock_count", nullable = false)
    private int lowStockCount;

    @Column(name = "total_stock_value", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalStockValue;

    @Column(name = "open_purchase_orders", nullable = false)
    private int openPurchaseOrders;

    @Column(name = "pending_customer_orders", nullable = false)
    private int pendingCustomerOrders;

    @Column(name = "dispatched_orders", nullable = false)
    private int dispatchedOrders;

    @Column(name = "captured_by", nullable = false, length = 120)
    private String capturedBy;

    @Column(name = "captured_at", nullable = false, updatable = false)
    private Instant capturedAt;

    protected KpiSnapshot() {
    }

    public KpiSnapshot(
            String snapshotLabel,
            int totalWarehouses,
            int activeSkus,
            int lowStockCount,
            BigDecimal totalStockValue,
            int openPurchaseOrders,
            int pendingCustomerOrders,
            int dispatchedOrders,
            String capturedBy
    ) {
        this.id = UUID.randomUUID();
        this.snapshotLabel = snapshotLabel;
        this.totalWarehouses = totalWarehouses;
        this.activeSkus = activeSkus;
        this.lowStockCount = lowStockCount;
        this.totalStockValue = totalStockValue != null ? totalStockValue : BigDecimal.ZERO;
        this.openPurchaseOrders = openPurchaseOrders;
        this.pendingCustomerOrders = pendingCustomerOrders;
        this.dispatchedOrders = dispatchedOrders;
        this.capturedBy = capturedBy;
        this.capturedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getSnapshotLabel() { return snapshotLabel; }
    public int getTotalWarehouses() { return totalWarehouses; }
    public int getActiveSkus() { return activeSkus; }
    public int getLowStockCount() { return lowStockCount; }
    public BigDecimal getTotalStockValue() { return totalStockValue; }
    public int getOpenPurchaseOrders() { return openPurchaseOrders; }
    public int getPendingCustomerOrders() { return pendingCustomerOrders; }
    public int getDispatchedOrders() { return dispatchedOrders; }
    public String getCapturedBy() { return capturedBy; }
    public Instant getCapturedAt() { return capturedAt; }
}