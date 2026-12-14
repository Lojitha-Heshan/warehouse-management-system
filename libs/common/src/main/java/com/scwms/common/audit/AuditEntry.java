package com.scwms.common.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Append-only security and operational audit record stored inside each service's own DB.
 */
@Entity
@Table(name = "audit_entries")
public class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor", nullable = false, updatable = false, length = 120)
    private String actor;

    @Column(name = "actor_id", updatable = false, length = 120)
    private String actorId;

    @Column(name = "action", nullable = false, updatable = false, length = 80)
    private String action;

    @Column(name = "entity_type", nullable = false, updatable = false, length = 80)
    private String entityType;

    @Column(name = "entity_id", updatable = false, length = 120)
    private String entityId;

    @Column(name = "outcome", nullable = false, updatable = false, length = 30)
    private String outcome;

    @Column(name = "details", updatable = false, length = 1000)
    private String details;

    @Column(name = "correlation_id", updatable = false, length = 64)
    private String correlationId;

    protected AuditEntry() {
    }

    public AuditEntry(
            String actor,
            String actorId,
            String action,
            String entityType,
            String entityId,
            String outcome,
            String details,
            String correlationId
    ) {
        this.occurredAt = Instant.now();
        this.actor = actor;
        this.actorId = actorId;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.outcome = outcome;
        this.details = details;
        this.correlationId = correlationId;
    }

    public Long getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActor() { return actor; }
    public String getActorId() { return actorId; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getOutcome() { return outcome; }
    public String getDetails() { return details; }
    public String getCorrelationId() { return correlationId; }
}