package org.bank.bms.notification.service;

import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.dto.NotificationResponseDto;
import org.bank.bms.notification.entity.Notification;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.repository.NotificationRepository;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private NotificationService notificationService;

    private UUID userId;
    private User user;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        user = new User("keycloak-subject", "customer@example.com");
        user.setId(userId);
    }

    @Test
    void createNotification_savesNotificationAndReturnsResponse() {
        UUID notificationId = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now();
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            notification.setId(notificationId);
            notification.setCreatedAt(createdAt);
            return notification;
        });

        NotificationResponseDto result = notificationService.createNotification(
                userId, "Account opened", "Your account is ready", NotificationType.ACCOUNT);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getUser()).isSameAs(user);
        assertThat(captor.getValue().getTitle()).isEqualTo("Account opened");
        assertThat(captor.getValue().getMessage()).isEqualTo("Your account is ready");
        assertThat(captor.getValue().getNotificationType()).isEqualTo(NotificationType.ACCOUNT);
        assertThat(result.id()).isEqualTo(notificationId);
        assertThat(result.createdAt()).isEqualTo(createdAt);
        assertThat(result.readAt()).isNull();
    }

    @Test
    void createNotification_throwsWhenUserDoesNotExist() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.createNotification(
                userId, "Title", "Message", NotificationType.GENERAL))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(userId.toString());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void getUserNotifications_returnsMappedNotificationsInRepositoryOrder() {
        Notification first = notification("First", null);
        Notification second = notification("Second", OffsetDateTime.now());
        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(userId))
                .thenReturn(List.of(first, second));

        List<NotificationResponseDto> result = notificationService.getUserNotifications(userId);

        assertThat(result).extracting(NotificationResponseDto::title)
                .containsExactly("First", "Second");
        assertThat(result.get(0).id()).isEqualTo(first.getId());
        verify(notificationRepository).findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Test
    void getUnreadNotifications_usesUnreadQueryAndMapsResults() {
        Notification unread = notification("Unread", null);
        when(notificationRepository.findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId))
                .thenReturn(List.of(unread));

        List<NotificationResponseDto> result = notificationService.getUnreadNotifications(userId);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().title()).isEqualTo("Unread");
        assertThat(result.getFirst().readAt()).isNull();
        verify(notificationRepository).findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId);
    }

    @Test
    void getUserNotifications_returnsEmptyListWhenNoNotificationsExist() {
        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of());
        assertThat(notificationService.getUserNotifications(userId)).isEmpty();
    }

    @Test
    void markAsRead_setsReadTimestampAndSavesWhenOwnedByUser() {
        Notification notification = notification("Payment received", null);
        notification.setUser(user);
        when(notificationRepository.findById(notification.getId())).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);

        NotificationResponseDto result = notificationService.markAsRead(notification.getId(), userId);

        assertThat(notification.getReadAt()).isNotNull();
        assertThat(result.readAt()).isEqualTo(notification.getReadAt());
        verify(notificationRepository).save(notification);
    }

    @Test
    void markAsRead_doesNotReplaceExistingReadTimestamp() {
        OffsetDateTime originalReadAt = OffsetDateTime.now().minusDays(1);
        Notification notification = notification("Already read", originalReadAt);
        notification.setUser(user);
        when(notificationRepository.findById(notification.getId())).thenReturn(Optional.of(notification));
        when(notificationRepository.save(notification)).thenReturn(notification);

        NotificationResponseDto result = notificationService.markAsRead(notification.getId(), userId);

        assertThat(notification.getReadAt()).isEqualTo(originalReadAt);
        assertThat(result.readAt()).isEqualTo(originalReadAt);
        verify(notificationRepository).save(notification);
    }

    @Test
    void markAsRead_throwsWhenNotificationDoesNotExist() {
        UUID notificationId = UUID.randomUUID();
        when(notificationRepository.findById(notificationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notificationService.markAsRead(notificationId, userId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(notificationId.toString());
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void markAsRead_rejectsNotificationOwnedByAnotherUser() {
        User anotherUser = new User("another-subject", "another@example.com");
        anotherUser.setId(UUID.randomUUID());
        Notification notification = notification("Private", null);
        notification.setUser(anotherUser);
        when(notificationRepository.findById(notification.getId())).thenReturn(Optional.of(notification));

        assertThatThrownBy(() -> notificationService.markAsRead(notification.getId(), userId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("not allowed");
        verify(notificationRepository, never()).save(any());
    }

    private Notification notification(String title, OffsetDateTime readAt) {
        Notification notification = new Notification();
        notification.setId(UUID.randomUUID());
        notification.setTitle(title);
        notification.setMessage("Message for " + title);
        notification.setNotificationType(NotificationType.GENERAL);
        notification.setCreatedAt(OffsetDateTime.now());
        notification.setReadAt(readAt);
        return notification;
    }
}
