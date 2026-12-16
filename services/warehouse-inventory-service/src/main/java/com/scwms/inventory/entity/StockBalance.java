package com.scwms.inventory.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "stock_balances",
        uniqueConstraints = @UniqueConstraint(name = "uq_stock_warehouse_item", columnNames = {"warehouse_id", "item_id"})
)
public class StockBalance {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private CatalogItem item;

    @Column(name = "on_hand_qty", nullable = false)
    private int onHandQty;

    @Column(name = "reserved_qty", nullable = false)
    private int reservedQty;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected StockBalance() {
    }

    public StockBalance(Warehouse warehouse, CatalogItem item) {
        this.id = UUID.randomUUID();
        this.warehouse = warehouse;
        this.item = item;
        this.onHandQty = 0;
        this.reservedQty = 0;
        this.updatedAt = Instant.now();
    }

    public int getAvailableQty() {
        return onHandQty - reservedQty;
    }

    public void receive(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        this.onHandQty += qty;
        this.updatedAt = Instant.now();
    }

    public void dispatch(int qty, boolean fromReserved) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (fromReserved) {
            if (this.reservedQty < qty) {
                throw new IllegalStateException("Insufficient reserved stock to dispatch");
            }
            this.reservedQty -= qty;
            this.onHandQty -= qty;
        } else {
            if (getAvailableQty() < qty) {
                throw new IllegalStateException("Insufficient available stock to dispatch");
            }
            this.onHandQty -= qty;
        }
        this.updatedAt = Instant.now();
    }

    public void reserve(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (getAvailableQty() < qty) {
            throw new IllegalStateException("Insufficient available stock to reserve");
        }
        this.reservedQty += qty;
        this.updatedAt = Instant.now();
    }

    public void releaseReservation(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (this.reservedQty < qty) {
            throw new IllegalStateException("Cannot release more than currently reserved quantity");
        }
        this.reservedQty -= qty;
        this.updatedAt = Instant.now();
    }

    public void adjustOut(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (getAvailableQty() < qty) {
            throw new IllegalStateException("Insufficient unreserved stock for negative adjustment");
        }
        this.onHandQty -= qty;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Warehouse getWarehouse() { return warehouse; }
    public CatalogItem getItem() { return item; }
    public int getOnHandQty() { return onHandQty; }
    public int getReservedQty() { return reservedQty; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
}