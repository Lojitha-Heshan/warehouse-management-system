package com.scwms.analytics.dto;

import com.scwms.analytics.domain.AlertSeverity;
import com.scwms.analytics.domain.AlertStatus;
import com.scwms.analytics.entity.OperationalAlert;

import java.time.Instant;
import java.util.UUID;

public record OperationalAlertResponse(
        UUID id,
        String alertType,
        AlertSeverity severity,
        String sourceService,
        String referenceKey,
        String title,
        String message,
        AlertStatus status,
        String acknowledgedBy,
        Instant acknowledgedAt,
        Instant createdAt
) {
    public static OperationalAlertResponse from(OperationalAlert alert) {
        return new OperationalAlertResponse(
                alert.getId(),
                alert.getAlertType(),
                alert.getSeverity(),
                alert.getSourceService(),
                alert.getReferenceKey(),
                alert.getTitle(),
                alert.getMessage(),
                alert.getStatus(),
                alert.getAcknowledgedBy(),
                alert.getAcknowledgedAt(),
                alert.getCreatedAt()
        );
    }
}