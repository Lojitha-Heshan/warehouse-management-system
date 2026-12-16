package com.scwms.inventory.entity;

import com.scwms.inventory.domain.MovementType;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock_movements")
public class StockMovement {

    @Id
    private UUID id;

    @Column(name = "reference_number", nullable = false, length = 64)
    private String referenceNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private CatalogItem item;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 30)
    private MovementType movementType;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(length = 500)
    private String reason;

    @Column(name = "performed_by", nullable = false, length = 120)
    private String performedBy;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected StockMovement() {
    }

    public StockMovement(
            String referenceNumber,
            Warehouse warehouse,
            CatalogItem item,
            MovementType movementType,
            int quantity,
            int balanceAfter,
            String reason,
            String performedBy
    ) {
        this.id = UUID.randomUUID();
        this.referenceNumber = referenceNumber;
        this.warehouse = warehouse;
        this.item = item;
        this.movementType = movementType;
        this.quantity = quantity;
        this.balanceAfter = balanceAfter;
        this.reason = reason;
        this.performedBy = performedBy;
        this.occurredAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getReferenceNumber() { return referenceNumber; }
    public Warehouse getWarehouse() { return warehouse; }
    public CatalogItem getItem() { return item; }
    public MovementType getMovementType() { return movementType; }
    public int getQuantity() { return quantity; }
    public int getBalanceAfter() { return balanceAfter; }
    public String getReason() { return reason; }
    public String getPerformedBy() { return performedBy; }
    public Instant getOccurredAt() { return occurredAt; }
}