package com.scwms.procurement.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "suppliers")
public class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "contact_email", nullable = false, length = 150)
    private String contactEmail;

    @Column(length = 40)
    private String phone;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupplierStatus status = SupplierStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Supplier() {
        // Required by JPA
    }

    public Supplier(String code, String name, String contactEmail, String phone, String address) {
        this.code = code.trim().toUpperCase();
        this.name = name.trim();
        this.contactEmail = contactEmail.trim().toLowerCase();
        this.phone = phone != null ? phone.trim() : null;
        this.address = address != null ? address.trim() : null;
        this.status = SupplierStatus.ACTIVE;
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

    public void updateDetails(String name, String contactEmail, String phone, String address) {
        this.name = name.trim();
        this.contactEmail = contactEmail.trim().toLowerCase();
        this.phone = phone != null ? phone.trim() : null;
        this.address = address != null ? address.trim() : null;
    }

    public void changeStatus(SupplierStatus newStatus) {
        this.status = newStatus;
    }

    public boolean isActive() {
        return this.status == SupplierStatus.ACTIVE;
    }

    // Getters
    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
    }

    public SupplierStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}