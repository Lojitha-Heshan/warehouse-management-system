package com.scwms.common.notify;

import com.scwms.common.web.CorrelationIdFilter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.MDC;

import java.time.Instant;

/**
 * Standard payload sent by domain microservices to notification-service.
 */
public record NotificationRequest(
        @NotBlank String sourceService,
        @NotBlank String eventType,
        @NotNull NotificationSeverity severity,
        @NotBlank String targetRole,
        @NotBlank String title,
        @NotBlank String message,
        String referenceId,
        String correlationId,
        Instant occurredAt
) {
    public static NotificationRequest of(
            String sourceService,
            String eventType,
            NotificationSeverity severity,
            String targetRole,
            String title,
            String message,
            String referenceId
    ) {
        return new NotificationRequest(
                sourceService,
                eventType,
                severity,
                targetRole,
                title,
                message,
                referenceId,
                MDC.get(CorrelationIdFilter.MDC_KEY),
                Instant.now()
        );
    }
}