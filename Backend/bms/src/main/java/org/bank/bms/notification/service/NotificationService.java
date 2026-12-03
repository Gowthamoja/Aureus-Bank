package org.bank.bms.notification.service;

import lombok.RequiredArgsConstructor;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.dto.NotificationResponseDto;
import org.bank.bms.notification.entity.Notification;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.repository.NotificationRepository;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationResponseDto createNotification(
            UUID userId,
            String title,
            String message,
            NotificationType notificationType) {

        User user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found with id: " + userId));

        Notification notification = new Notification();
        notification.setUser(user);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setNotificationType(notificationType);

        Notification savedNotification =
                notificationRepository.save(notification);

        return mapToDto(savedNotification);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponseDto> getUserNotifications(UUID userId) {

        return notificationRepository
                .findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::mapToDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NotificationResponseDto> getUnreadNotifications(UUID userId) {

        return notificationRepository
                .findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::mapToDto)
                .toList();
    }

    @Transactional
    public NotificationResponseDto markAsRead(
            UUID notificationId,
            UUID userId) {

        Notification notification = notificationRepository
                .findById(notificationId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Notification not found with id: " + notificationId));

        if (!notification.getUser().getId().equals(userId)) {
            throw new AccessDeniedException(
                    "You are not allowed to access this notification");
        }

        if (notification.getReadAt() == null) {
            notification.setReadAt(OffsetDateTime.now());
        }

        Notification updatedNotification =
                notificationRepository.save(notification);

        return mapToDto(updatedNotification);
    }

    private NotificationResponseDto mapToDto(Notification notification) {

        return new NotificationResponseDto(
                notification.getId(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getNotificationType(),
                notification.getCreatedAt(),
                notification.getReadAt()
        );
    }
}