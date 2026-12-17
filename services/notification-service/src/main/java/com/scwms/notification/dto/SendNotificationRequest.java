package com.scwms.notification.dto;

import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SendNotificationRequest(
        @NotNull(message = "Notification channel is required")
        NotificationChannel channel,

        @NotBlank(message = "Event type is required")
        @Size(max = 60, message = "Event type must not exceed 60 characters")
        String eventType,

        @NotNull(message = "Severity is required")
        NotificationSeverity severity,

        @NotBlank(message = "Recipient is required")
        @Size(max = 160, message = "Recipient must not exceed 160 characters")
        String recipient,

        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject must not exceed 200 characters")
        String subject,

        @NotBlank(message = "Body is required")
        @Size(max = 2000, message = "Body must not exceed 2000 characters")
        String body,

        @NotBlank(message = "Source service is required")
        @Size(max = 60, message = "Source service must not exceed 60 characters")
        String sourceService,

        @Size(max = 120, message = "Reference key must not exceed 120 characters")
        String referenceKey,

        @Size(max = 160, message = "Idempotency key must not exceed 160 characters")
        String idempotencyKey
) {
}