package com.scwms.fulfilment.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "customer_order_lines")
public class CustomerOrderLine {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CustomerOrder order;

    @Column(name = "item_id", nullable = false)
    private UUID itemId;

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(name = "item_name", nullable = false, length = 150)
    private String itemName;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    protected CustomerOrderLine() {
    }

    public CustomerOrderLine(UUID itemId, String sku, String itemName, int quantity, BigDecimal unitPrice) {
        this.id = UUID.randomUUID();
        this.itemId = itemId;
        this.sku = sku;
        this.itemName = itemName;
        this.quantity = quantity;
        this.unitPrice = unitPrice != null ? unitPrice : BigDecimal.ZERO;
    }

    void setOrder(CustomerOrder order) {
        this.order = order;
    }

    public BigDecimal getLineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public UUID getId() { return id; }
    public CustomerOrder getOrder() { return order; }
    public UUID getItemId() { return itemId; }
    public String getSku() { return sku; }
    public String getItemName() { return itemName; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
}