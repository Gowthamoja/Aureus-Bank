package org.bank.bms.notification.event;

import org.bank.bms.notification.entity.NotificationType;

import java.util.UUID;

public record NotificationRequestedEvent(
        UUID userId,
        String title,
        String message,
        NotificationType notificationType
) {
}