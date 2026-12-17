package com.scwms.notification.controller;

import com.scwms.common.web.PageResponse;
import com.scwms.notification.domain.NotificationStatus;
import com.scwms.notification.dto.NotificationResponse;
import com.scwms.notification.dto.NotificationSummaryResponse;
import com.scwms.notification.dto.SendNotificationRequest;
import com.scwms.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'ANALYST')")
    public NotificationResponse sendNotification(@Valid @RequestBody SendNotificationRequest request) {
        return notificationService.sendNotification(request);
    }

    @GetMapping("/summary")
    @PreAuthorize("isAuthenticated()")
    public NotificationSummaryResponse getSummary() {
        return notificationService.getSummary();
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<NotificationResponse> listNotifications(
            @RequestParam(required = false) String recipient,
            @RequestParam(required = false) NotificationStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return notificationService.listNotifications(recipient, status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public NotificationResponse getNotificationById(@PathVariable UUID id) {
        return notificationService.getNotificationById(id);
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public NotificationResponse markAsRead(@PathVariable UUID id) {
        return notificationService.markAsRead(id);
    }
}