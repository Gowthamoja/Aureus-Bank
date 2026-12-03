package org.bank.bms.notification.controller;

import lombok.RequiredArgsConstructor;
import org.bank.bms.notification.dto.NotificationResponseDto;
import org.bank.bms.notification.service.NotificationService;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.bank.bms.exception.ResourceNotFoundException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final UserRepository userRepository;

    @GetMapping("/me")
    public ResponseEntity<List<NotificationResponseDto>> getMyNotifications(
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = getUserId(jwt.getSubject());

        return ResponseEntity.ok(
                notificationService.getUserNotifications(userId));
    }

    @GetMapping("/me/unread")
    public ResponseEntity<List<NotificationResponseDto>> getUnreadNotifications(
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = getUserId(jwt.getSubject());

        return ResponseEntity.ok(
                notificationService.getUnreadNotifications(userId));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<NotificationResponseDto> markAsRead(
            @PathVariable UUID notificationId,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = getUserId(jwt.getSubject());

        return ResponseEntity.ok(
                notificationService.markAsRead(notificationId, userId));
    }

    private UUID getUserId(String keycloakSubject) {

        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));

        return user.getId();
    }
}