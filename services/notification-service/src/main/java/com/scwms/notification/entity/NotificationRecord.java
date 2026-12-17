package com.scwms.notification.entity;

import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.domain.NotificationStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class NotificationRecord {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationChannel channel;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationSeverity severity;

    @Column(nullable = false, length = 160)
    private String recipient;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, length = 2000)
    private String body;

    @Column(name = "source_service", nullable = false, length = 60)
    private String sourceService;

    @Column(name = "reference_key", length = 120)
    private String referenceKey;

    @Column(name = "idempotency_key", length = 160)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status;

    @Column(name = "provider_message_id", length = 120)
    private String providerMessageId;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_by", nullable = false, length = 120)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected NotificationRecord() {
    }

    public NotificationRecord(
            NotificationChannel channel,
            String eventType,
            NotificationSeverity severity,
            String recipient,
            String subject,
            String body,
            String sourceService,
            String referenceKey,
            String idempotencyKey,
            String createdBy
    ) {
        this.id = UUID.randomUUID();
        this.channel = channel;
        this.eventType = eventType;
        this.severity = severity;
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
        this.sourceService = sourceService;
        this.referenceKey = referenceKey;
        this.idempotencyKey = idempotencyKey;
        this.status = NotificationStatus.PENDING;
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public void markSent(String providerMessageId) {
        this.status = NotificationStatus.SENT;
        this.providerMessageId = providerMessageId;
        this.errorMessage = null;
        this.sentAt = Instant.now();
    }

    public void markFailed(String errorMessage) {
        this.status = NotificationStatus.FAILED;
        this.errorMessage = (errorMessage != null && errorMessage.length() > 500)
                ? errorMessage.substring(0, 500)
                : errorMessage;
    }

    public void markRead() {
        if (this.status == NotificationStatus.READ) {
            return;
        }
        if (this.status != NotificationStatus.SENT) {
            throw new IllegalStateException(
                    "Only SENT notifications can be marked as READ. Current status: " + this.status
            );
        }
        this.status = NotificationStatus.READ;
        this.readAt = Instant.now();
    }

    public UUID getId() { return id; }
    public NotificationChannel getChannel() { return channel; }
    public String getEventType() { return eventType; }
    public NotificationSeverity getSeverity() { return severity; }
    public String getRecipient() { return recipient; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public String getSourceService() { return sourceService; }
    public String getReferenceKey() { return referenceKey; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public NotificationStatus getStatus() { return status; }
    public String getProviderMessageId() { return providerMessageId; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getSentAt() { return sentAt; }
    public Instant getReadAt() { return readAt; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}