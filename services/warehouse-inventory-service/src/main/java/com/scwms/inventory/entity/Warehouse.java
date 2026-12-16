package com.scwms.inventory.entity;

import com.scwms.inventory.domain.WarehouseStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "warehouses")
public class Warehouse {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 255)
    private String location;

    @Column(name = "capacity_units", nullable = false)
    private Integer capacityUnits;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WarehouseStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Warehouse() {
    }

    public Warehouse(String code, String name, String location, Integer capacityUnits) {
        this.id = UUID.randomUUID();
        this.code = code;
        this.name = name;
        this.location = location;
        this.capacityUnits = capacityUnits;
        this.status = WarehouseStatus.ACTIVE;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String name, String location, Integer capacityUnits, WarehouseStatus status) {
        this.name = name;
        this.location = location;
        this.capacityUnits = capacityUnits;
        if (status != null) {
            this.status = status;
        }
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getLocation() { return location; }
    public Integer getCapacityUnits() { return capacityUnits; }
    public WarehouseStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}