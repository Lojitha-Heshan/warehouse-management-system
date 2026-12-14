package com.scwms.common.notify;

import com.scwms.common.client.ServiceAuthInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Non-blocking helper client that dispatches operational alerts to notification-service
 * without failing the caller's primary database transaction if notifications are degraded.
 */
@Component
public class NotificationClient {

    private static final Logger log = LoggerFactory.getLogger(NotificationClient.class);

    private final RestClient restClient;

    public NotificationClient(
            ServiceAuthInterceptor authInterceptor,
            @Value("${scwms.services.notification-url:http://localhost:8084}") String notificationBaseUrl
    ) {
        this.restClient = RestClient.builder()
                .baseUrl(notificationBaseUrl)
                .requestInterceptor(authInterceptor)
                .build();
    }

    public void dispatch(NotificationRequest request) {
        try {
            restClient.post()
                    .uri("/api/notifications/internal")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn(
                    "Failed to dispatch notification [eventType={}, referenceId={}]: {}",
                    request.eventType(),
                    request.referenceId(),
                    ex.getMessage()
            );
        }
    }
}