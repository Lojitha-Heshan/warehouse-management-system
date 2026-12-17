package com.scwms.analytics.client;

import com.scwms.analytics.entity.OperationalAlert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NotificationServiceClient {

    private static final Logger log = LoggerFactory.getLogger(NotificationServiceClient.class);
    private static final String LOW_STOCK_RECIPIENT = "warehouse-managers";

    private final RestClient notificationClient;

    public NotificationServiceClient(
            RestClient.Builder builder,
            @Value("${scwms.services.notification-url}") String notificationUrl
    ) {
        this.notificationClient = builder.baseUrl(notificationUrl).build();
    }

    public boolean sendLowStockAlertNotification(OperationalAlert alert) {
        NotificationDispatchRequest payload = new NotificationDispatchRequest(
                "IN_APP",
                "LOW_STOCK_ALERT",
                alert.getSeverity().name(),
                LOW_STOCK_RECIPIENT,
                alert.getTitle(),
                alert.getMessage(),
                "analytics-service",
                alert.getReferenceKey(),
                "ANALYTICS_ALERT:" + alert.getId()
        );

        try {
            RestClient.RequestBodySpec spec = notificationClient.post()
                    .uri("/api/notifications")
                    .contentType(MediaType.APPLICATION_JSON);

            String token = resolveBearerToken();
            if (token != null) {
                spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            }

            String correlationId = MDC.get("correlationId");
            if (correlationId != null && !correlationId.isBlank()) {
                spec.header("X-Correlation-Id", correlationId);
            }

            spec.body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Dispatched low-stock notification for alertId={} ref={}",
                    alert.getId(), alert.getReferenceKey());
            return true;
        } catch (Exception ex) {
            log.warn("Failed to notify notification-service for alertId={} ref={}: {}",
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