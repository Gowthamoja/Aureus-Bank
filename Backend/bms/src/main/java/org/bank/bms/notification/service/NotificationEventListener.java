package org.bank.bms.notification.service;

import lombok.RequiredArgsConstructor;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.notification.event.RegistrationOtpGeneratedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    private final NotificationService notificationService;
    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleNotificationRequested(
            NotificationRequestedEvent event) {

        notificationService.createNotification(
                event.userId(),
                event.title(),
                event.message(),
                event.notificationType()
        );
    }

    @Async
    @EventListener
    public void handleRegistrationOtpGenerated(RegistrationOtpGeneratedEvent event) {
        emailService.sendRegistrationOtpEmail(
                event.userEmail(),
                event.otpCode(),
                event.validityInMinutes()
        );
    }
}