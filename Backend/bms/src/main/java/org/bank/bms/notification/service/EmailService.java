
package org.bank.bms.notification.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;

@Service
public class EmailService {

    private static final DateTimeFormatter LOCK_EXPIRY_FORMATTER =
            new DateTimeFormatterBuilder()
                    .appendPattern("uuuu-MM-dd'T'HH:mm:ss")
                    .appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true)
                    .appendOffset("+HH:MM", "Z")
                    .toFormatter();

    private final JavaMailSender mailSender;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendNotificationEmail(
            String toEmail,
            String title,
            String messageContent
    ) {
        String htmlBody = """
                <div style="font-family: Arial, sans-serif; padding: 20px; color: #333;">
                    <h2 style="color: #1a365d;">%s</h2>
                    <p>%s</p>
                    <hr style="border: 0; border-top: 1px solid #eee; margin: 20px 0;" />
                    <p style="font-size: 12px; color: #777;">This is an automated notification from your Bank Management System.</p>
                </div>
                """.formatted(title, messageContent);

        sendHtmlEmail(toEmail, title, htmlBody);
    }

    public void sendPinLockedEmail(
            String toEmail,
            String customerName,
            OffsetDateTime lockedUntil
    ) {
        String subject = "SECURITY ALERT: Transaction PIN Locked";

        String formattedLockedUntil =
                LOCK_EXPIRY_FORMATTER.format(lockedUntil);

        String htmlBody = """
                <div style="font-family: Arial, sans-serif; padding: 20px; color: #333;">
                    <h2 style="color: #c53030;">Security Alert: T-PIN Locked</h2>
                    <p>Hello %s,</p>
                    <p>Your Transaction PIN has been <strong>locked for 24 hours</strong> due to 3 consecutive failed attempts.</p>
                    <p><strong>Locked Until:</strong> %s</p>
                    <p>If you did not initiate these requests, please contact bank support immediately.</p>
                </div>
                """.formatted(customerName, formattedLockedUntil);

        sendHtmlEmail(toEmail, subject, htmlBody);
    }

    private void sendHtmlEmail(
            String toEmail,
            String subject,
            String htmlContent
    ) {
        try {
            MimeMessage message = mailSender.createMimeMessage();

            MimeMessageHelper helper =
                    new MimeMessageHelper(message, true, "UTF-8");

            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            mailSender.send(message);

        } catch (MessagingException e) {
            System.err.println(
                    "Failed to send email to "
                            + toEmail + ": " + e.getMessage()
            );
        }
    }

    public void sendRegistrationOtpEmail(
            String toEmail,
            String otpCode,
            int validityMinutes
    ) {
        String subject = "Verify Your Email - Registration OTP";

        String htmlBody = """
                <div style="font-family: Arial, sans-serif; padding: 20px; color: #333;">
                    <h2 style="color: #1a365d;">Email Verification Code</h2>
                    <p>Thank you for initiating your registration with our Bank Management System.</p>
                    <p>Your 6-digit verification OTP code is:</p>
                    <div style="background-color: #f7fafc; padding: 15px; text-align: center; font-size: 28px; font-weight: bold; letter-spacing: 5px; color: #2b6cb0; border-radius: 8px; margin: 20px 0;">
                        %s
                    </div>
                    <p style="color: #e53e3e; font-size: 13px;">This code is valid for <strong>%d minutes</strong>. Do not share this OTP with anyone.</p>
                </div>
                """.formatted(otpCode, validityMinutes);

        sendHtmlEmail(toEmail, subject, htmlBody);
    }
}
