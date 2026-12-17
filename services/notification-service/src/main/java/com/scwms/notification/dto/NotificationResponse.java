package com.scwms.notification.dto;

import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.domain.NotificationStatus;
import com.scwms.notification.entity.NotificationRecord;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        NotificationChannel channel,
        String eventType,
        NotificationSeverity severity,
        String recipient,
        String subject,
        String body,
        String sourceService,
        String referenceKey,
        String idempotencyKey,
        NotificationStatus status,
        String providerMessageId,
        String errorMessage,
        Instant sentAt,
        Instant readAt,
        String createdBy,
        Instant createdAt
) {
    public static NotificationResponse from(NotificationRecord record) {
        return new NotificationResponse(
                record.getId(),
                record.getChannel(),
                record.getEventType(),
                record.getSeverity(),
                record.getRecipient(),
                record.getSubject(),
                record.getBody(),
                record.getSourceService(),
                record.getReferenceKey(),
                record.getIdempotencyKey(),
                record.getStatus(),
                record.getProviderMessageId(),
                record.getErrorMessage(),
                record.getSentAt(),
                record.getReadAt(),
                record.getCreatedBy(),
                record.getCreatedAt()
        );
    }
}