package com.ieltspath.notification.infrastructure.push;

import com.ieltspath.notification.application.NotificationCopy;

public record PushCopy(String title, String body) {
    public static PushCopy forEventType(String eventType) {
        NotificationCopy copy = NotificationCopy.forEventType(eventType);
        return new PushCopy(copy.title(), copy.body());
    }
}
