package com.scwms.procurement.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "po_number", nullable = false, unique = true, length = 40)
    private String poNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PurchaseOrderStatus status = PurchaseOrderStatus.DRAFT;

    @Column(name = "expected_delivery_date")
    private LocalDate expectedDeliveryDate;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    protected PurchaseOrder() {
        // Required by JPA
    }

    public PurchaseOrder(
            String poNumber,
            Supplier supplier,
            UUID warehouseId,
            LocalDate expectedDeliveryDate,
            String currency,
            String notes,
            String createdBy
    ) {
        this.poNumber = poNumber.trim().toUpperCase();
        this.supplier = supplier;
        this.warehouseId = warehouseId;
        this.expectedDeliveryDate = expectedDeliveryDate;
        this.currency = (currency != null && !currency.isBlank()) ? currency.trim().toUpperCase() : "USD";
        this.notes = notes != null ? notes.trim() : null;
        this.createdBy = createdBy;
        this.status = PurchaseOrderStatus.DRAFT;
        this.totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void addLine(PurchaseOrderLine line) {
        ensureEditable();
        line.assignTo(this);
        this.lines.add(line);
        recalculateTotal();
    }

    public void clearLines() {
        ensureEditable();
        this.lines.clear();
        recalculateTotal();
    }

    public void updateDraftDetails(LocalDate expectedDeliveryDate, String currency, String notes) {
        ensureEditable();
        this.expectedDeliveryDate = expectedDeliveryDate;
        if (currency != null && !currency.isBlank()) {
            this.currency = currency.trim().toUpperCase();
        }
        this.notes = notes != null ? notes.trim() : null;
    }

    public void submit() {
        if (this.status != PurchaseOrderStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT purchase orders can be submitted");
        }
        if (this.lines.isEmpty()) {
            throw new IllegalStateException("Cannot submit a purchase order with no line items");
        }
        this.status = PurchaseOrderStatus.SUBMITTED;
    }

    public void approve(String approverId) {
        if (this.status != PurchaseOrderStatus.SUBMITTED) {
            throw new IllegalStateException("Only SUBMITTED purchase orders can be approved");
        }
        this.approvedBy = approverId;
        this.status = PurchaseOrderStatus.APPROVED;
    }

    public void cancel() {
        if (this.status.isTerminal() || this.status == PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new IllegalStateException("Cannot cancel purchase order in status: " + this.status);
        }
        this.status = PurchaseOrderStatus.CANCELLED;
    }

    public void refreshReceiptStatus() {
        if (this.status != PurchaseOrderStatus.APPROVED && this.status != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new IllegalStateException("Goods can only be received for APPROVED or PARTIALLY_RECEIVED orders");
        }
        boolean allReceived = this.lines.stream().allMatch(PurchaseOrderLine::isFullyReceived);
        boolean anyReceived = this.lines.stream().anyMatch(line -> line.getReceivedQty() > 0);

        if (allReceived) {
            this.status = PurchaseOrderStatus.RECEIVED;
        } else if (anyReceived) {
            this.status = PurchaseOrderStatus.PARTIALLY_RECEIVED;
        }
    }

    public void recalculateTotal() {
        this.totalAmount = this.lines.stream()
                .map(PurchaseOrderLine::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private void ensureEditable() {
        if (!this.status.isEditable()) {
            throw new IllegalStateException("Purchase order cannot be modified in status: " + this.status);
        }
    }

    // Getters
    public UUID getId() {
        return id;
    }

    public String getPoNumber() {
        return poNumber;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public PurchaseOrderStatus getStatus() {
        return status;
    }

    public LocalDate getExpectedDeliveryDate() {
        return expectedDeliveryDate;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getNotes() {
        return notes;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public List<PurchaseOrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}