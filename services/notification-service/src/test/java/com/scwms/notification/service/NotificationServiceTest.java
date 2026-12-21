package com.scwms.notification.service;

import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.notification.dispatcher.NotificationDispatcher;
import com.scwms.notification.dispatcher.NotificationDispatcher.DispatchResult;
import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.domain.NotificationStatus;
import com.scwms.notification.dto.NotificationResponse;
import com.scwms.notification.dto.NotificationSummaryResponse;
import com.scwms.notification.dto.SendNotificationRequest;
import com.scwms.notification.entity.NotificationRecord;
import com.scwms.notification.repository.NotificationRecordRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRecordRepository notificationRepository;

    @Mock
    private NotificationDispatcher dispatcher;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private NotificationService notificationService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private SendNotificationRequest sampleRequest(String referenceKey, String idempotencyKey) {
        return new SendNotificationRequest(
                NotificationChannel.EMAIL, "  low_stock_alert  ", NotificationSeverity.WARNING,
                "  mgr@acme.test  ", "  Subject  ", "  Body  ", "  analytics-service  ",
                referenceKey, idempotencyKey
        );
    }

    @Test
    void sendNotification_existingIdempotencyKey_returnsExistingWithoutDispatchSaveOrAudit() {
        NotificationRecord existing = new NotificationRecord(
                NotificationChannel.IN_APP, "EVT", NotificationSeverity.INFO,
                "ops", "S", "B", "src", "ref", "IDEM-1", "system"
        );
        existing.markSent("INAPP-1");
        when(notificationRepository.findByIdempotencyKey("IDEM-1")).thenReturn(Optional.of(existing));

        NotificationResponse response = notificationService.sendNotification(sampleRequest("REF-1", "  IDEM-1  "));

        assertEquals(existing.getId(), response.id());
        verifyNoInteractions(dispatcher, auditService);
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void sendNotification_dispatchSuccess_normalizesFieldsMarksSentSavesAndAuditsSuccess() {
        Jwt jwt = Jwt.withTokenValue("tok").header("alg", "none").subject("u1").claim("preferred_username", "heshan").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        when(dispatcher.dispatch(any(NotificationRecord.class))).thenReturn(new DispatchResult(true, "SIM-EMAIL-01", null));
        when(notificationRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse response = notificationService.sendNotification(sampleRequest("   ", "   "));

        assertEquals("LOW_STOCK_ALERT", response.eventType());
        assertEquals("mgr@acme.test", response.recipient());
        assertEquals("Subject", response.subject());
        assertEquals("Body", response.body());
        assertEquals("analytics-service", response.sourceService());
        assertNull(response.referenceKey());
        assertNull(response.idempotencyKey());
        assertEquals(NotificationStatus.SENT, response.status());
        assertEquals("SIM-EMAIL-01", response.providerMessageId());
        assertEquals("heshan", response.createdBy());
        verify(auditService).log(eq("SEND_NOTIFICATION"), eq("NOTIFICATION"), eq(response.id().toString()), eq("SUCCESS"), contains("status=SENT"));
    }

    @Test
    void sendNotification_dispatchFailureAndException_markFailedAndAuditFailure() {
        when(notificationRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        when(dispatcher.dispatch(any(NotificationRecord.class)))
                .thenReturn(new DispatchResult(false, null, "provider offline"))
                .thenThrow(new RuntimeException("SMTP timeout"));

        NotificationResponse failedResult = notificationService.sendNotification(sampleRequest("REF-1", null));
        assertEquals(NotificationStatus.FAILED, failedResult.status());
        assertEquals("provider offline", failedResult.errorMessage());
        assertEquals("system", failedResult.createdBy());
        verify(auditService).log(eq("SEND_NOTIFICATION"), eq("NOTIFICATION"), eq(failedResult.id().toString()), eq("FAILURE"), contains("status=FAILED"));

        NotificationResponse thrownResult = notificationService.sendNotification(sampleRequest("REF-2", null));
        assertEquals(NotificationStatus.FAILED, thrownResult.status());
        assertEquals("SMTP timeout", thrownResult.errorMessage());
        verify(auditService).log(eq("SEND_NOTIFICATION"), eq("NOTIFICATION"), eq(thrownResult.id().toString()), eq("FAILURE"), contains("status=FAILED"));
    }

    @Test
    void listNotifications_delegatesAcrossAllFourFilterCombinations() {
        Pageable pageable = PageRequest.of(0, 10);
        NotificationRecord rec = new NotificationRecord(
                NotificationChannel.IN_APP, "EVT", NotificationSeverity.INFO,
                "ops", "S", "B", "src", null, null, "system"
        );
        Page<NotificationRecord> page = new PageImpl<>(List.of(rec), pageable, 1);

        when(notificationRepository.findByRecipientAndStatusOrderByCreatedAtDesc("ops", NotificationStatus.SENT, pageable)).thenReturn(page);
        when(notificationRepository.findByRecipientOrderByCreatedAtDesc("ops", pageable)).thenReturn(page);
        when(notificationRepository.findByStatusOrderByCreatedAtDesc(NotificationStatus.FAILED, pageable)).thenReturn(page);
        when(notificationRepository.findAllByOrderByCreatedAtDesc(pageable)).thenReturn(page);

        PageResponse<NotificationResponse> r1 = notificationService.listNotifications(" ops ", NotificationStatus.SENT, pageable);
        PageResponse<NotificationResponse> r2 = notificationService.listNotifications(" ops ", null, pageable);
        PageResponse<NotificationResponse> r3 = notificationService.listNotifications("   ", NotificationStatus.FAILED, pageable);
        PageResponse<NotificationResponse> r4 = notificationService.listNotifications(null, null, pageable);

        assertNotNull(r1);
        assertNotNull(r2);
        assertNotNull(r3);
        assertNotNull(r4);
        verify(notificationRepository).findByRecipientAndStatusOrderByCreatedAtDesc("ops", NotificationStatus.SENT, pageable);
        verify(notificationRepository).findByRecipientOrderByCreatedAtDesc("ops", pageable);
        verify(notificationRepository).findByStatusOrderByCreatedAtDesc(NotificationStatus.FAILED, pageable);
        verify(notificationRepository).findAllByOrderByCreatedAtDesc(pageable);
    }

    @Test
    void markAsRead_handlesSentReadAndFailedStates() {
        NotificationRecord sent = new NotificationRecord(
                NotificationChannel.IN_APP, "EVT", NotificationSeverity.INFO,
                "ops", "S", "B", "src", null, null, "sys"
        );
        sent.markSent("INAPP-1");
        when(notificationRepository.findById(sent.getId())).thenReturn(Optional.of(sent));
        when(notificationRepository.save(any(NotificationRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationResponse readResp = notificationService.markAsRead(sent.getId());
        assertEquals(NotificationStatus.READ, readResp.status());
        verify(auditService).log(eq("MARK_NOTIFICATION_READ"), eq("NOTIFICATION"), eq(sent.getId().toString()), eq("SUCCESS"), contains("recipient=ops"));

        NotificationRecord alreadyRead = new NotificationRecord(
                NotificationChannel.IN_APP, "EVT", NotificationSeverity.INFO,
                "ops", "S", "B", "src", null, null, "sys"
        );
        alreadyRead.markSent("INAPP-2");
        alreadyRead.markRead();
        when(notificationRepository.findById(alreadyRead.getId())).thenReturn(Optional.of(alreadyRead));
        assertEquals(NotificationStatus.READ, notificationService.markAsRead(alreadyRead.getId()).status());
        verify(notificationRepository, never()).save(alreadyRead);

        NotificationRecord failed = new NotificationRecord(
                NotificationChannel.EMAIL, "EVT", NotificationSeverity.INFO,
                "ops", "S", "B", "src", null, null, "sys"
        );
        failed.markFailed("boom");
        when(notificationRepository.findById(failed.getId())).thenReturn(Optional.of(failed));
        ApiException invalid = assertThrows(ApiException.class, () -> notificationService.markAsRead(failed.getId()));
        assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatus());
        assertEquals("INVALID_NOTIFICATION_TRANSITION", invalid.getCode());
    }

    @Test
    void getById_andGetSummary_returnExpectedValues() {
        NotificationRecord rec = new NotificationRecord(
                NotificationChannel.IN_APP, "EVT", NotificationSeverity.INFO,
                "ops", "S", "B", "src", null, null, "sys"
        );
        when(notificationRepository.findById(rec.getId())).thenReturn(Optional.of(rec));
        assertEquals(rec.getId(), notificationService.getNotificationById(rec.getId()).id());

        UUID missing = UUID.randomUUID();
        when(notificationRepository.findById(missing)).thenReturn(Optional.empty());
        ApiException notFound = assertThrows(ApiException.class, () -> notificationService.getNotificationById(missing));
        assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
        assertEquals("NOTIFICATION_NOT_FOUND", notFound.getCode());

        when(notificationRepository.count()).thenReturn(10L);
        when(notificationRepository.countByStatus(NotificationStatus.PENDING)).thenReturn(1L);
        when(notificationRepository.countByStatus(NotificationStatus.SENT)).thenReturn(5L);
        when(notificationRepository.countByStatus(NotificationStatus.FAILED)).thenReturn(2L);
        when(notificationRepository.countByStatus(NotificationStatus.READ)).thenReturn(2L);

        NotificationSummaryResponse summary = notificationService.getSummary();
        assertEquals(10L, summary.totalNotifications());
        assertEquals(1L, summary.pendingCount());
        assertEquals(5L, summary.sentCount());
        assertEquals(2L, summary.failedCount());
        assertEquals(2L, summary.readCount());
    }
}
