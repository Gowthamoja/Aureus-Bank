package org.bank.bms.notification.event;

public record RegistrationOtpGeneratedEvent(
        String userEmail,
        String otpCode,
        int validityInMinutes
) {
}