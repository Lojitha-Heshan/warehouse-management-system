package com.scwms.common.notify;

import java.time.Instant;

/**
 * Shared Kafka event payload for asynchronous notification delivery.
 */
public record NotificationEvent(
        String channel,
        String eventType,
        String severity,
        String recipient,
        String subject,
        String body,
        String sourceService,
        String referenceKey,
        String idempotencyKey,
        String correlationId,
        Instant occurredAt
) {
    public static final String TOPIC = "scwms.notifications";
}