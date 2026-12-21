package com.scwms.notification.dispatcher;

import com.scwms.notification.dispatcher.NotificationDispatcher.DispatchResult;
import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.domain.NotificationSeverity;
import com.scwms.notification.entity.NotificationRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimulatedNotificationDispatcherTest {

    private NotificationRecord recordFor(NotificationChannel channel) {
        return new NotificationRecord(
                channel, "TEST_EVENT", NotificationSeverity.WARNING,
                "ops@acme.test", "Subj", "Body", "analytics-service",
                "REF-1", "IDEM-1", "system"
        );
    }

    @Test
    void dispatch_inAppChannel_alwaysSucceedsEvenWhenSimulatedModeIsFalse() {
        SimulatedNotificationDispatcher dispatcher = new SimulatedNotificationDispatcher(false, "noreply@scwms.local");

        DispatchResult result = dispatcher.dispatch(recordFor(NotificationChannel.IN_APP));

        assertTrue(result.success());
        assertTrue(result.providerMessageId().startsWith("INAPP-"));
        assertNull(result.errorMessage());
    }

    @Test
    void dispatch_externalChannels_simulateWhenEnabledAndFailWhenDisabled() {
        SimulatedNotificationDispatcher simulated = new SimulatedNotificationDispatcher(true, "noreply@scwms.local");
        SimulatedNotificationDispatcher disabled = new SimulatedNotificationDispatcher(false, "noreply@scwms.local");

        for (NotificationChannel ch : new NotificationChannel[]{
                NotificationChannel.EMAIL, NotificationChannel.SMS, NotificationChannel.WEBHOOK
        }) {
            DispatchResult ok = simulated.dispatch(recordFor(ch));
            assertTrue(ok.success());
            assertTrue(ok.providerMessageId().startsWith("SIM-" + ch.name() + "-"));
            assertNull(ok.errorMessage());

            DispatchResult fail = disabled.dispatch(recordFor(ch));
            assertFalse(fail.success());
            assertNull(fail.providerMessageId());
            assertEquals("External provider not configured for channel: " + ch, fail.errorMessage());
        }
    }
}
