package com.scwms.inventory.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "catalog_items")
public class CatalogItem {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 80)
    private String category;

    @Column(name = "unit_of_measure", nullable = false, length = 20)
    private String unitOfMeasure;

    @Column(name = "reorder_level", nullable = false)
    private Integer reorderLevel;

    @Column(name = "unit_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitCost;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CatalogItem() {
    }

    public CatalogItem(
            String sku,
            String name,
            String description,
            String category,
            String unitOfMeasure,
            Integer reorderLevel,
            BigDecimal unitCost
    ) {
        this.id = UUID.randomUUID();
        this.sku = sku;
        this.name = name;
        this.description = description;
        this.category = category;
        this.unitOfMeasure = (unitOfMeasure == null || unitOfMeasure.isBlank()) ? "UNIT" : unitOfMeasure;
        this.reorderLevel = reorderLevel != null ? reorderLevel : 10;
        this.unitCost = unitCost != null ? unitCost : BigDecimal.ZERO;
        this.active = true;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(
            String name,
            String description,
            String category,
            String unitOfMeasure,
            Integer reorderLevel,
            BigDecimal unitCost,
            Boolean active
    ) {
        this.name = name;
        this.description = description;
        this.category = category;
        if (unitOfMeasure != null && !unitOfMeasure.isBlank()) {
            this.unitOfMeasure = unitOfMeasure;
        }
        if (reorderLevel != null) {
            this.reorderLevel = reorderLevel;
        }
        if (unitCost != null) {
            this.unitCost = unitCost;
        }
        if (active != null) {
            this.active = active;
        }
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getSku() { return sku; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getCategory() { return category; }
    public String getUnitOfMeasure() { return unitOfMeasure; }
    public Integer getReorderLevel() { return reorderLevel; }
    public BigDecimal getUnitCost() { return unitCost; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}