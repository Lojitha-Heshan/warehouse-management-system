package com.scwms.analytics.entity;

import com.scwms.analytics.domain.AlertSeverity;
import com.scwms.analytics.domain.AlertStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "operational_alerts")
public class OperationalAlert {

    @Id
    private UUID id;

    @Column(name = "alert_type", nullable = false, length = 40)
    private String alertType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertSeverity severity;

    @Column(name = "source_service", nullable = false, length = 60)
    private String sourceService;

    @Column(name = "reference_key", nullable = false, length = 120)
    private String referenceKey;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AlertStatus status;

    @Column(name = "acknowledged_by", length = 120)
    private String acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OperationalAlert() {
    }

    public OperationalAlert(
            String alertType,
            AlertSeverity severity,
            String sourceService,
            String referenceKey,
            String title,
            String message
    ) {
        this.id = UUID.randomUUID();
        this.alertType = alertType;
        this.severity = severity;
        this.sourceService = sourceService;
        this.referenceKey = referenceKey;
        this.title = title;
        this.message = message;
        this.status = AlertStatus.OPEN;
        this.createdAt = Instant.now();
    }

    public void acknowledge(String actor) {
        if (this.status != AlertStatus.OPEN) {
            throw new IllegalStateException("Only OPEN alerts can be acknowledged. Current status: " + this.status);
        }
        this.status = AlertStatus.ACKNOWLEDGED;
        this.acknowledgedBy = actor;
        this.acknowledgedAt = Instant.now();
    }

    public void resolve() {
        this.status = AlertStatus.RESOLVED;
    }

    public UUID getId() { return id; }
    public String getAlertType() { return alertType; }
    public AlertSeverity getSeverity() { return severity; }
    public String getSourceService() { return sourceService; }
    public String getReferenceKey() { return referenceKey; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public AlertStatus getStatus() { return status; }
    public String getAcknowledgedBy() { return acknowledgedBy; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public Instant getCreatedAt() { return createdAt; }
}