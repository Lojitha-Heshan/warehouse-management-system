package com.scwms.analytics.client;

import com.scwms.analytics.entity.OperationalAlert;
import com.scwms.common.notify.NotificationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;

@Component
public class NotificationServiceClient {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceClient.class);
    private static final String LOW_STOCK_RECIPIENT = "warehouse-managers";

    private final RestClient notificationClient;
    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    public NotificationServiceClient(
            RestClient.Builder builder,
            @Value("${scwms.services.notification-url}") String notificationUrl,
            KafkaTemplate<String, NotificationEvent> kafkaTemplate
    ) {
        this.notificationClient = builder.baseUrl(notificationUrl).build();
        this.kafkaTemplate = kafkaTemplate;
    }

    public boolean sendLowStockAlertNotification(OperationalAlert alert) {
        String correlationId = MDC.get("correlationId");
        String idempotencyKey = "ANALYTICS_ALERT:" + alert.getId();

        NotificationEvent event = new NotificationEvent(
                "IN_APP",
                "LOW_STOCK_ALERT",
                alert.getSeverity().name(),
                LOW_STOCK_RECIPIENT,
                alert.getTitle(),
                alert.getMessage(),
                "analytics-service",
                alert.getReferenceKey(),
                idempotencyKey,
                correlationId,
                Instant.now()
        );

        try {
            kafkaTemplate.send(NotificationEvent.TOPIC, alert.getReferenceKey(), event);
            log.info("Published low-stock notification event to Kafka [topic={}, alertId={}, ref={}]",
                    NotificationEvent.TOPIC, alert.getId(), alert.getReferenceKey());
            return true;
        } catch (Exception kafkaEx) {
            log.warn("Kafka publish failed for alertId={} ref={}, falling back to REST: {}",
                    alert.getId(), alert.getReferenceKey(), kafkaEx.getMessage());
            return sendViaRestFallback(alert, correlationId, idempotencyKey);
        }
    }

    private boolean sendViaRestFallback(OperationalAlert alert, String correlationId, String idempotencyKey) {
        NotificationDispatchRequest payload = new NotificationDispatchRequest(
                "IN_APP",
                "LOW_STOCK_ALERT",
                alert.getSeverity().name(),
                LOW_STOCK_RECIPIENT,
                alert.getTitle(),
                alert.getMessage(),
                "analytics-service",
                alert.getReferenceKey(),
                idempotencyKey
        );

        try {
            RestClient.RequestBodySpec spec = notificationClient.post()
                    .uri("/api/notifications")
                    .contentType(MediaType.APPLICATION_JSON);

            String token = resolveBearerToken();
            if (token != null) {
                spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            }

            if (correlationId != null && !correlationId.isBlank()) {
                spec.header("X-Correlation-Id", correlationId);
            }

            spec.body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Dispatched low-stock notification via REST fallback for alertId={} ref={}",
                    alert.getId(), alert.getReferenceKey());
            return true;
        } catch (Exception ex) {
            log.warn("Failed to notify notification-service via REST fallback for alertId={} ref={}: {}",
                    alert.getId(), alert.getReferenceKey(), ex.getMessage());
            return false;
        }
    }

    private String resolveBearerToken() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return jwtAuth.getToken().getTokenValue();
        }
        return null;
    }

    private record NotificationDispatchRequest(
            String channel,
            String eventType,
            String severity,
            String recipient,
            String subject,
            String body,
            String sourceService,
            String referenceKey,
            String idempotencyKey
    ) {
    }
}