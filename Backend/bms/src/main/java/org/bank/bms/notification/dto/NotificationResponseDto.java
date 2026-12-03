package org.bank.bms.notification.dto;

import org.bank.bms.notification.entity.NotificationType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NotificationResponseDto(
        UUID id,
        String title,
        String message,
        NotificationType notificationType,
        OffsetDateTime createdAt,
        OffsetDateTime readAt
) {
}