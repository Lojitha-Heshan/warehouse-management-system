package com.scwms.notification.kafka;

import com.scwms.common.notify.NotificationEvent;
import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.domain.NotificationStatus;
import com.scwms.notification.dto.NotificationResponse;
import com.scwms.notification.dto.SendNotificationRequest;
import com.scwms.notification.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationEventConsumerTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private NotificationEventConsumer consumer;

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    private NotificationResponse dummyResponse(SendNotificationRequest req) {
        return new NotificationResponse(
                UUID.randomUUID(), req.channel(), req.eventType(), req.severity(),
                req.recipient(), req.subject(), req.body(), req.sourceService(),
                req.referenceKey(), req.idempotencyKey(), NotificationStatus.SENT,
                "INAPP-12345678", null, Instant.now(), null, "system", Instant.now()
        );
    }

    @Test
    void onNotificationEvent_propagatesMdcClearsAfterAndMapsKnownEnums() {
        NotificationEvent event = new NotificationEvent(
                " email ", "LOW_STOCK_ALERT", " critical ", "mgr@acme.test",
                "Low stock", "Body", "analytics-service", "REF-1", "IDEM-1",
                "corr-kafka-42", Instant.now()
        );
        AtomicReference<String> mdcInside = new AtomicReference<>();
        when(notificationService.sendNotification(any(SendNotificationRequest.class))).thenAnswer(inv -> {
            mdcInside.set(MDC.get("correlationId"));
            return dummyResponse(inv.getArgument(0));
        });

        consumer.onNotificationEvent(event);

        assertEquals("corr-kafka-42", mdcInside.get());
        assertNull(MDC.get("correlationId"));

        ArgumentCaptor<SendNotificationRequest> captor = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationService).sendNotification(captor.capture());
        SendNotificationRequest sent = captor.getValue();
        assertEquals(NotificationChannel.EMAIL, sent.channel());
        assertEquals(NotificationSeverity.CRITICAL, sent.severity());
        assertEquals("mgr@acme.test", sent.recipient());
        assertEquals("IDEM-1", sent.idempotencyKey());
    }

    @Test
    void onNotificationEvent_unknownOrBlankChannelAndSeverity_defaultToInAppAndInfo() {
        NotificationEvent blankEvent = new NotificationEvent(
                "   ", "EVT", null, "ops", "S", "B", "src", "ref", "k1", null, Instant.now()
        );
        NotificationEvent unknownEvent = new NotificationEvent(
                "PIGEON", "EVT", "SEVERE", "ops", "S", "B", "src", "ref", "k2", "   ", Instant.now()
        );
        when(notificationService.sendNotification(any(SendNotificationRequest.class)))
                .thenAnswer(inv -> dummyResponse(inv.getArgument(0)));

        consumer.onNotificationEvent(blankEvent);
        consumer.onNotificationEvent(unknownEvent);

        ArgumentCaptor<SendNotificationRequest> captor = ArgumentCaptor.forClass(SendNotificationRequest.class);
        verify(notificationService, org.mockito.Mockito.times(2)).sendNotification(captor.capture());
        for (SendNotificationRequest req : captor.getAllValues()) {
            assertEquals(NotificationChannel.IN_APP, req.channel());
            assertEquals(NotificationSeverity.INFO, req.severity());
        }
    }

    @Test
    void onNotificationEvent_whenServiceThrows_swallowsExceptionAndClearsMdc() {
        NotificationEvent event = new NotificationEvent(
                "IN_APP", "EVT", "INFO", "ops", "S", "B", "src", "ref", "k3", "corr-err", Instant.now()
        );
        when(notificationService.sendNotification(any(SendNotificationRequest.class)))
                .thenThrow(new RuntimeException("DB error"));

        assertDoesNotThrow(() -> consumer.onNotificationEvent(event));
        assertNull(MDC.get("correlationId"));
    }
}
