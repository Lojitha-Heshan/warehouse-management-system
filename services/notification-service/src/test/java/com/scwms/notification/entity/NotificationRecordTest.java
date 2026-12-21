package com.scwms.notification.entity;

import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.domain.NotificationStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationRecordTest {

    private NotificationRecord newRecord() {
        return new NotificationRecord(
                NotificationChannel.EMAIL, "ORDER_DISPATCHED", NotificationSeverity.INFO,
                "user@acme.test", "Subject", "Body", "fulfilment-service",
                "ORD-1", "KEY-1", "heshan"
        );
    }

    @Test
    void markFailed_truncatesErrorAt500CharsAndPreservesNull() {
        NotificationRecord r = newRecord();
        r.markFailed("x".repeat(620));
        assertEquals(NotificationStatus.FAILED, r.getStatus());
        assertEquals(500, r.getErrorMessage().length());

        r.markFailed(null);
        assertNull(r.getErrorMessage());
        assertThrows(IllegalStateException.class, r::markRead);
    }

    @Test
    void markSentAndMarkRead_clearPriorErrorAndKeepReadIdempotent() {
        NotificationRecord r = newRecord();
        assertThrows(IllegalStateException.class, r::markRead);

        r.markFailed("transient error");
        r.markSent("SIM-EMAIL-12345678");
        assertEquals(NotificationStatus.SENT, r.getStatus());
        assertEquals("SIM-EMAIL-12345678", r.getProviderMessageId());
        assertNull(r.getErrorMessage());
        assertNotNull(r.getSentAt());

        r.markRead();
        assertEquals(NotificationStatus.READ, r.getStatus());
        assertNotNull(r.getReadAt());
        var firstReadAt = r.getReadAt();

        r.markRead();
        assertEquals(firstReadAt, r.getReadAt());
    }
}
