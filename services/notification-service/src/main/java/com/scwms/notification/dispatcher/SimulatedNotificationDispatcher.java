package com.scwms.notification.dispatcher;

import com.scwms.notification.domain.NotificationChannel;
import com.scwms.notification.entity.NotificationRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class SimulatedNotificationDispatcher implements NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(SimulatedNotificationDispatcher.class);

    private final boolean simulatedMode;
    private final String defaultFrom;

    public SimulatedNotificationDispatcher(
            @Value("${scwms.notification.simulated-mode:true}") boolean simulatedMode,
            @Value("${scwms.notification.default-from:noreply@scwms.local}") String defaultFrom
    ) {
        this.simulatedMode = simulatedMode;
        this.defaultFrom = defaultFrom;
    }

    @Override
    public DispatchResult dispatch(NotificationRecord record) {
        String shortRef = UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        if (record.getChannel() == NotificationChannel.IN_APP) {
            String messageId = "INAPP-" + shortRef;
            log.info(
                    "Stored IN_APP notification id={} recipient={} event={} severity={} ref={} messageId={}",
                    record.getId(), record.getRecipient(), record.getEventType(),
                    record.getSeverity(), record.getReferenceKey(), messageId
            );
            return new DispatchResult(true, messageId, null);
        }

        if (!simulatedMode) {
            log.warn(
                    "External provider not configured for channel={} notificationId={} recipient={}",
                    record.getChannel(), record.getId(), record.getRecipient()
            );
            return new DispatchResult(
                    false,
                    null,
                    "External provider not configured for channel: " + record.getChannel()
            );
        }

        String providerMessageId = "SIM-" + record.getChannel().name() + "-" + shortRef;
        log.info(
                "[SIMULATED DISPATCH] channel={} from={} to={} severity={} event={} subject=\"{}\" ref={} providerMessageId={}",
                record.getChannel(), defaultFrom, record.getRecipient(),
                record.getSeverity(), record.getEventType(), record.getSubject(),
                record.getReferenceKey(), providerMessageId
        );
        return new DispatchResult(true, providerMessageId, null);
    }
}