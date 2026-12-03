package org.bank.bms.notification.service;

import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.notification.event.RegistrationOtpGeneratedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {

    @Mock private NotificationService notificationService;
    @Mock private EmailService emailService;
    @InjectMocks private NotificationEventListener listener;

    @Test
    void handleNotificationRequested_delegatesEventDataToNotificationService() {
        UUID userId = UUID.randomUUID();
        NotificationRequestedEvent event = new NotificationRequestedEvent(
                userId, "Transfer complete", "Your transfer was successful", NotificationType.TRANSACTION);

        listener.handleNotificationRequested(event);

        verify(notificationService).createNotification(userId, "Transfer complete",
                "Your transfer was successful", NotificationType.TRANSACTION);
    }

    @Test
    void handleRegistrationOtpGenerated_sendsOtpEmail() {
        RegistrationOtpGeneratedEvent event = new RegistrationOtpGeneratedEvent(
                "customer@example.com", "123456", 10);

        listener.handleRegistrationOtpGenerated(event);

        verify(emailService).sendRegistrationOtpEmail("customer@example.com", "123456", 10);
    }
}
