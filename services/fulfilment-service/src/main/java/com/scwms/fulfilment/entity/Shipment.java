package com.scwms.fulfilment.entity;

import com.scwms.fulfilment.domain.ShipmentStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipments")
public class Shipment {

    @Id
    private UUID id;

    @Column(name = "shipment_number", nullable = false, unique = true, length = 40)
    private String shipmentNumber;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private CustomerOrder order;

    @Column(nullable = false, length = 100)
    private String carrier;

    @Column(name = "tracking_number", nullable = false, unique = true, length = 100)
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ShipmentStatus status;

    @Column(name = "dispatched_by", nullable = false, length = 120)
    private String dispatchedBy;

    @Column(name = "dispatched_at", nullable = false, updatable = false)
    private Instant dispatchedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    protected Shipment() {
    }

    public Shipment(
            String shipmentNumber,
            CustomerOrder order,
            String carrier,
            String trackingNumber,
            String dispatchedBy
    ) {
        this.id = UUID.randomUUID();
        this.shipmentNumber = shipmentNumber;
        this.order = order;
        this.carrier = carrier;
        this.trackingNumber = trackingNumber;
        this.status = ShipmentStatus.DISPATCHED;
        this.dispatchedBy = dispatchedBy;
        this.dispatchedAt = Instant.now();
    }

    public void updateStatus(ShipmentStatus newStatus) {
        if (this.status == ShipmentStatus.DELIVERED) {
            throw new IllegalStateException("Delivered shipment cannot change status");
        }
        if (newStatus == ShipmentStatus.DISPATCHED) {
            throw new IllegalStateException("Cannot revert shipment back to DISPATCHED");
        }
        this.status = newStatus;
        if (newStatus == ShipmentStatus.DELIVERED) {
            this.deliveredAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public String getShipmentNumber() { return shipmentNumber; }
    public CustomerOrder getOrder() { return order; }
    public String getCarrier() { return carrier; }
    public String getTrackingNumber() { return trackingNumber; }
    public ShipmentStatus getStatus() { return status; }
    public String getDispatchedBy() { return dispatchedBy; }
    public Instant getDispatchedAt() { return dispatchedAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
}