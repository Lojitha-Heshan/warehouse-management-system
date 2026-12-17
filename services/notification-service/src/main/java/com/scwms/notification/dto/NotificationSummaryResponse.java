package com.scwms.notification.dto;

public record NotificationSummaryResponse(
        long totalNotifications,
        long pendingCount,
        long sentCount,
        long failedCount,
        long readCount
) {
}