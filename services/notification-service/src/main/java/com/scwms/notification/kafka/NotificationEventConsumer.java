package com.scwms.notification.kafka;

import com.scwms.common.notify.NotificationEvent;
import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.dto.SendNotificationRequest;
import com.scwms.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventConsumer.class);

    private final NotificationService notificationService;

    public NotificationEventConsumer(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @KafkaListener(
            topics = NotificationEvent.TOPIC,
            groupId = "${spring.kafka.consumer.group-id:notification-service}"
    )
    public void onNotificationEvent(NotificationEvent event) {
        if (event.correlationId() != null && !event.correlationId().isBlank()) {
            MDC.put("correlationId", event.correlationId());
        }
        try {
            NotificationChannel channel = parseChannel(event.channel());
            NotificationSeverity severity = parseSeverity(event.severity());

            SendNotificationRequest request = new SendNotificationRequest(
                    channel,
                    event.eventType(),
                    severity,
                    event.recipient(),
                    event.subject(),
                    event.body(),
                    event.sourceService(),
                    event.referenceKey(),
                    event.idempotencyKey()
            );

            var saved = notificationService.sendNotification(request);
            log.info("Consumed Kafka notification event [topic={}, eventType={}, ref={}, id={}, status={}]",
                    NotificationEvent.TOPIC, event.eventType(), event.referenceKey(), saved.id(), saved.status());
        } catch (Exception ex) {
            log.error("Failed to process Kafka notification event [eventType={}, ref={}]: {}",
                    event.eventType(), event.referenceKey(), ex.getMessage(), ex);
        } finally {
            MDC.remove("correlationId");
        }
    }

    private NotificationChannel parseChannel(String raw) {
        if (raw == null || raw.isBlank()) {
            return NotificationChannel.IN_APP;
        }
        try {
            return NotificationChannel.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            log.warn("Unknown notification channel '{}', defaulting to IN_APP", raw);
            return NotificationChannel.IN_APP;
        }
    }

    private NotificationSeverity parseSeverity(String raw) {
        if (raw == null || raw.isBlank()) {
            return NotificationSeverity.INFO;
        }
        try {
            return NotificationSeverity.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            log.warn("Unknown notification severity '{}', defaulting to INFO", raw);
            return NotificationSeverity.INFO;
        }
    }
}