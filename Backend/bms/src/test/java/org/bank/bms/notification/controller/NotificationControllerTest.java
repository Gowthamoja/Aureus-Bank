package org.bank.bms.notification.controller;

import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.dto.NotificationResponseDto;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.service.NotificationService;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock private NotificationService notificationService;
    @Mock private UserRepository userRepository;
    @InjectMocks private NotificationController controller;

    private UUID userId;
    private Jwt jwt;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject("keycloak-user-subject")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        User user = new User("keycloak-user-subject", "customer@example.com");
        user.setId(userId);
        lenient().when(userRepository.findByKeycloakSubject("keycloak-user-subject"))
                .thenReturn(Optional.of(user));
    }

    @Test
    void getMyNotifications_returnsCurrentUsersNotifications() {
        NotificationResponseDto dto = response(UUID.randomUUID(), "Welcome", null);
        when(notificationService.getUserNotifications(userId)).thenReturn(List.of(dto));

        ResponseEntity<List<NotificationResponseDto>> response = controller.getMyNotifications(jwt);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).containsExactly(dto);
        verify(notificationService).getUserNotifications(userId);
    }

    @Test
    void getUnreadNotifications_returnsOnlyUnreadNotificationsFromService() {
        NotificationResponseDto dto = response(UUID.randomUUID(), "Unread", null);
        when(notificationService.getUnreadNotifications(userId)).thenReturn(List.of(dto));

        ResponseEntity<List<NotificationResponseDto>> response = controller.getUnreadNotifications(jwt);

        assertThat(response.getBody()).containsExactly(dto);
        verify(notificationService).getUnreadNotifications(userId);
    }

    @Test
    void markAsRead_passesNotificationAndAuthenticatedUserIds() {
        UUID notificationId = UUID.randomUUID();
        NotificationResponseDto dto = response(notificationId, "Payment", OffsetDateTime.now());
        when(notificationService.markAsRead(notificationId, userId)).thenReturn(dto);

        ResponseEntity<NotificationResponseDto> response = controller.markAsRead(notificationId, jwt);

        assertThat(response.getBody()).isEqualTo(dto);
        verify(notificationService).markAsRead(notificationId, userId);
    }

    @Test
    void getMyNotifications_throwsWhenJwtSubjectHasNoLocalUser() {
        when(userRepository.findByKeycloakSubject("keycloak-user-subject")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.getMyNotifications(jwt))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");
        verifyNoInteractions(notificationService);
    }

    @Test
    void getUnreadNotifications_throwsWhenJwtSubjectHasNoLocalUser() {
        when(userRepository.findByKeycloakSubject("keycloak-user-subject")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.getUnreadNotifications(jwt))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(notificationService);
    }

    private NotificationResponseDto response(UUID id, String title, OffsetDateTime readAt) {
        return new NotificationResponseDto(id, title, "Message", NotificationType.GENERAL,
                OffsetDateTime.now(), readAt);
    }
}
