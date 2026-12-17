package com.scwms.fulfilment.client;

import com.scwms.fulfilment.entity.CustomerOrder;
import com.scwms.fulfilment.entity.Shipment;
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
    private static final String FALLBACK_RECIPIENT = "fulfilment-ops";

    private final RestClient notificationClient;

    public NotificationServiceClient(
            RestClient.Builder restClientBuilder,
            @Value("${scwms.services.notification-url}") String notificationServiceUrl
    ) {
        this.notificationClient = restClientBuilder
                .baseUrl(notificationServiceUrl)
                .build();
    }

    public boolean sendOrderDispatchedNotification(Shipment shipment) {
        CustomerOrder order = shipment.getOrder();
        boolean hasEmail = order.getCustomerEmail() != null && !order.getCustomerEmail().isBlank();

        String channel = hasEmail ? "EMAIL" : "IN_APP";
        String recipient = hasEmail ? order.getCustomerEmail().trim() : FALLBACK_RECIPIENT;

        String body = String.format(
                "Hi %s, your order %s has been dispatched via %s. Tracking number: %s (Shipment: %s).",
                order.getCustomerName(),
                order.getOrderNumber(),
                shipment.getCarrier(),
                shipment.getTrackingNumber(),
                shipment.getShipmentNumber()
        );

        NotificationDispatchRequest payload = new NotificationDispatchRequest(
                channel,
                "ORDER_DISPATCHED",
                "INFO",
                recipient,
                "Order " + order.getOrderNumber() + " dispatched",
                body,
                "fulfilment-service",
                order.getOrderNumber(),
                "ORDER_DISPATCHED:" + shipment.getId()
        );

        try {
            RestClient.RequestBodySpec requestSpec = notificationClient.post()
                    .uri("/api/notifications")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload);

            String bearerToken = resolveCurrentBearerToken();
            if (bearerToken != null) {
                requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
            }

            String correlationId = MDC.get("correlationId");
            if (correlationId != null && !correlationId.isBlank()) {
                requestSpec.header("X-Correlation-Id", correlationId);
            }

            requestSpec.retrieve().toBodilessEntity();

            log.info("Dispatched ORDER_DISPATCHED notification for order={} shipment={} channel={} recipient={}",
                    order.getOrderNumber(), shipment.getShipmentNumber(), channel, recipient);
            return true;
        } catch (Exception ex) {
            log.warn("Failed to send ORDER_DISPATCHED notification for order={} shipment={}: {}",
                    order.getOrderNumber(), shipment.getShipmentNumber(), ex.getMessage());
            return false;
        }
    }

    private String resolveCurrentBearerToken() {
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