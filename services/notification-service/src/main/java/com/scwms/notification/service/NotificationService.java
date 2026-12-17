package com.scwms.notification.service;

import com.scwms.common.CurrentUser;
import com.scwms.common.audit.AuditService;
import com.scwms.common.error.ApiException;
import com.scwms.common.web.PageResponse;
import com.scwms.notification.dispatcher.NotificationDispatcher;
import com.scwms.notification.dispatcher.NotificationDispatcher.DispatchResult;
import com.scwms.notification.domain.NotificationStatus;
import com.scwms.notification.dto.NotificationResponse;
import com.scwms.notification.dto.NotificationSummaryResponse;
import com.scwms.notification.dto.SendNotificationRequest;
import com.scwms.notification.entity.NotificationRecord;
import com.scwms.notification.repository.NotificationRecordRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class NotificationService {

    private final NotificationRecordRepository notificationRepository;
    private final NotificationDispatcher dispatcher;
    private final AuditService auditService;

    public NotificationService(
            NotificationRecordRepository notificationRepository,
            NotificationDispatcher dispatcher,
            AuditService auditService
    ) {
        this.notificationRepository = notificationRepository;
        this.dispatcher = dispatcher;
        this.auditService = auditService;
    }

    @Transactional
    public NotificationResponse sendNotification(SendNotificationRequest request) {
        String idempotencyKey = normalizeOptional(request.idempotencyKey());
        if (idempotencyKey != null) {
            Optional<NotificationRecord> existing = notificationRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return NotificationResponse.from(existing.get());
            }
        }

        String actor = CurrentUser.get().map(CurrentUser::username).orElse("system");
        String eventType = request.eventType().trim().toUpperCase(Locale.ROOT);
        String referenceKey = normalizeOptional(request.referenceKey());

        NotificationRecord record = new NotificationRecord(
                request.channel(),
                eventType,
                request.severity(),
                request.recipient().trim(),
                request.subject().trim(),
                request.body().trim(),
                request.sourceService().trim(),
                referenceKey,
                idempotencyKey,
                actor
        );

        DispatchResult result;
        try {
            result = dispatcher.dispatch(record);
        } catch (Exception ex) {
            result = new DispatchResult(false, null, ex.getMessage());
        }

        if (result.success()) {
            record.markSent(result.providerMessageId());
        } else {
            record.markFailed(result.errorMessage());
        }

        NotificationRecord saved = notificationRepository.save(record);

        auditService.log(
                "SEND_NOTIFICATION",
                "NOTIFICATION",
                saved.getId().toString(),
                result.success() ? "SUCCESS" : "FAILURE",
                "channel=" + saved.getChannel()
                        + ", event=" + saved.getEventType()
                        + ", recipient=" + saved.getRecipient()
                        + ", status=" + saved.getStatus()
        );

        return NotificationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public NotificationResponse getNotificationById(UUID id) {
        NotificationRecord record = findOrThrow(id);
        return NotificationResponse.from(record);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listNotifications(
            String recipient,
            NotificationStatus status,
            Pageable pageable
    ) {
        String normalizedRecipient = normalizeOptional(recipient);
        Page<NotificationRecord> page;

        if (normalizedRecipient != null && status != null) {
            page = notificationRepository.findByRecipientAndStatusOrderByCreatedAtDesc(
                    normalizedRecipient, status, pageable
            );
        } else if (normalizedRecipient != null) {
            page = notificationRepository.findByRecipientOrderByCreatedAtDesc(normalizedRecipient, pageable);
        } else if (status != null) {
            page = notificationRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        } else {
            page = notificationRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        return PageResponse.from(page.map(NotificationResponse::from));
    }

    @Transactional
    public NotificationResponse markAsRead(UUID id) {
        NotificationRecord record = findOrThrow(id);
        NotificationStatus previousStatus = record.getStatus();

        try {
            record.markRead();
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_NOTIFICATION_TRANSITION", ex.getMessage());
        }

        if (previousStatus == NotificationStatus.READ) {
            return NotificationResponse.from(record);
        }

        NotificationRecord saved = notificationRepository.save(record);
        auditService.log(
                "MARK_NOTIFICATION_READ",
                "NOTIFICATION",
                saved.getId().toString(),
                "SUCCESS",
                "Marked notification as READ for recipient=" + saved.getRecipient()
        );

        return NotificationResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public NotificationSummaryResponse getSummary() {
        long total = notificationRepository.count();
        long pending = notificationRepository.countByStatus(NotificationStatus.PENDING);
        long sent = notificationRepository.countByStatus(NotificationStatus.SENT);
        long failed = notificationRepository.countByStatus(NotificationStatus.FAILED);
        long read = notificationRepository.countByStatus(NotificationStatus.READ);

        return new NotificationSummaryResponse(total, pending, sent, failed, read);
    }

    private NotificationRecord findOrThrow(UUID id) {
        return notificationRepository.findById(id)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND,
                        "NOTIFICATION_NOT_FOUND",
                        "Notification not found: " + id
                ));
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}