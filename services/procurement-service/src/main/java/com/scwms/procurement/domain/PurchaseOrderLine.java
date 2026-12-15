package com.scwms.procurement.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "purchase_order_lines")
public class PurchaseOrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(name = "product_name", nullable = false, length = 150)
    private String productName;

    @Column(name = "ordered_qty", nullable = false)
    private int orderedQty;

    @Column(name = "received_qty", nullable = false)
    private int receivedQty = 0;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "line_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal;

    protected PurchaseOrderLine() {
        // Required by JPA
    }

    public PurchaseOrderLine(String sku, String productName, int orderedQty, BigDecimal unitPrice) {
        if (orderedQty <= 0) {
            throw new IllegalArgumentException("Ordered quantity must be greater than zero");
        }
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Unit price cannot be negative");
        }
        this.sku = sku.trim().toUpperCase();
        this.productName = productName.trim();
        this.orderedQty = orderedQty;
        this.receivedQty = 0;
        this.unitPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
        this.lineTotal = this.unitPrice
                .multiply(BigDecimal.valueOf(orderedQty))
                .setScale(2, RoundingMode.HALF_UP);
    }

    void assignTo(PurchaseOrder purchaseOrder) {
        this.purchaseOrder = purchaseOrder;
    }

    public void recordReceipt(int qtyReceived) {
        if (qtyReceived <= 0) {
            throw new IllegalArgumentException("Received quantity must be positive");
        }
        if (this.receivedQty + qtyReceived > this.orderedQty) {
            throw new IllegalStateException("Received quantity cannot exceed ordered quantity for SKU: " + this.sku);
        }
        this.receivedQty += qtyReceived;
    }

    public boolean isFullyReceived() {
        return this.receivedQty >= this.orderedQty;
    }

    public int getRemainingQty() {
        return this.orderedQty - this.receivedQty;
    }

    // Getters
    public UUID getId() {
        return id;
    }

    public PurchaseOrder getPurchaseOrder() {
        return purchaseOrder;
    }

    public String getSku() {
        return sku;
    }

    public String getProductName() {
        return productName;
    }

    public int getOrderedQty() {
        return orderedQty;
    }

    public int getReceivedQty() {
        return receivedQty;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}