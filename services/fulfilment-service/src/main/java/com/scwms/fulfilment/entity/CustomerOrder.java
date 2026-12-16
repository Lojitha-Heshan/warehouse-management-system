package com.scwms.fulfilment.entity;

import com.scwms.fulfilment.domain.OrderStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "customer_orders")
public class CustomerOrder {

    @Id
    private UUID id;

    @Column(name = "order_number", nullable = false, unique = true, length = 40)
    private String orderNumber;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "customer_email", length = 150)
    private String customerEmail;

    @Column(name = "shipping_address", nullable = false, length = 500)
    private String shippingAddress;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status;

    @Column(length = 500)
    private String notes;

    @Column(name = "created_by", nullable = false, length = 120)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CustomerOrderLine> lines = new ArrayList<>();

    protected CustomerOrder() {
    }

    public CustomerOrder(
            String orderNumber,
            String customerName,
            String customerEmail,
            String shippingAddress,
            UUID warehouseId,
            String notes,
            String createdBy
    ) {
        this.id = UUID.randomUUID();
        this.orderNumber = orderNumber;
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.shippingAddress = shippingAddress;
        this.warehouseId = warehouseId;
        this.status = OrderStatus.PENDING;
        this.notes = notes;
        this.createdBy = createdBy;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void addLine(CustomerOrderLine line) {
        line.setOrder(this);
        this.lines.add(line);
    }

    public void markReserved() {
        if (this.status != OrderStatus.PENDING) {
            throw new IllegalStateException("Only PENDING orders can be reserved. Current status: " + this.status);
        }
        this.status = OrderStatus.RESERVED;
        this.updatedAt = Instant.now();
    }

    public void markDispatched() {
        if (this.status != OrderStatus.RESERVED) {
            throw new IllegalStateException("Only RESERVED orders can be dispatched. Current status: " + this.status);
        }
        this.status = OrderStatus.DISPATCHED;
        this.updatedAt = Instant.now();
    }

    public void markDelivered() {
        if (this.status != OrderStatus.DISPATCHED) {
            throw new IllegalStateException("Only DISPATCHED orders can be marked delivered. Current status: " + this.status);
        }
        this.status = OrderStatus.DELIVERED;
        this.updatedAt = Instant.now();
    }

    public void markCancelled() {
        if (this.status != OrderStatus.PENDING && this.status != OrderStatus.RESERVED) {
            throw new IllegalStateException("Cannot cancel order in status: " + this.status);
        }
        this.status = OrderStatus.CANCELLED;
        this.updatedAt = Instant.now();
    }

    public BigDecimal getTotalAmount() {
        return lines.stream()
                .map(CustomerOrderLine::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public UUID getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public String getCustomerName() { return customerName; }
    public String getCustomerEmail() { return customerEmail; }
    public String getShippingAddress() { return shippingAddress; }
    public UUID getWarehouseId() { return warehouseId; }
    public OrderStatus getStatus() { return status; }
    public String getNotes() { return notes; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<CustomerOrderLine> getLines() { return lines; }
}