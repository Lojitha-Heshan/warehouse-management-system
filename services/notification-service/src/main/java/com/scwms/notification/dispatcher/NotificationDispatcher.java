package com.scwms.notification.dispatcher;

import com.scwms.notification.entity.NotificationRecord;

public interface NotificationDispatcher {

    DispatchResult dispatch(NotificationRecord record);

    record DispatchResult(
            boolean success,
            String providerMessageId,
            String errorMessage
    ) {
    }
}