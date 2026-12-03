package org.bank.bms.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.bank.bms.notification.entity.NotificationType;

public record CreateNotificationRequestDto(

        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title cannot exceed 150 characters")
        String title,

        @NotBlank(message = "Message is required")
        String message,

        @NotNull(message = "Notification type is required")
        NotificationType notificationType
) {
}