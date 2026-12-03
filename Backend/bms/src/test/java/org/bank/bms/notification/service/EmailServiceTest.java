package org.bank.bms.notification.service;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class EmailServiceTest {

    private JavaMailSender mailSender;
    private EmailService emailService;
    private MimeMessage mimeMessage;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        emailService = new EmailService(mailSender);
        mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
    }

    @Test
    void sendNotificationEmail_buildsHtmlMessageAndSendsIt() throws Exception {
        emailService.sendNotificationEmail("customer@example.com", "Account update", "Your account is active");

        assertThat(mimeMessage.getSubject()).isEqualTo("Account update");
        assertThat(mimeMessage.getAllRecipients()[0].toString()).isEqualTo("customer@example.com");
        assertThat(readHtml(mimeMessage)).contains("Account update", "Your account is active");
        verify(mailSender).send(mimeMessage);
    }

    @Test
    void sendPinLockedEmail_includesCustomerAndLockExpiry() throws Exception {
        String lockedUntil = "2026-11-16T20:00:00+05:30";

        emailService.sendPinLockedEmail("customer@example.com", "Test Customer",
                java.time.OffsetDateTime.parse(lockedUntil));

        assertThat(mimeMessage.getSubject()).contains("PIN Locked");
        assertThat(readHtml(mimeMessage)).contains("Test Customer", lockedUntil, "24 hours");
        verify(mailSender).send(mimeMessage);
    }

    @Test
    void sendRegistrationOtpEmail_includesOtpAndValidity() throws Exception {
        emailService.sendRegistrationOtpEmail("customer@example.com", "654321", 15);

        assertThat(mimeMessage.getSubject()).isEqualTo("Verify Your Email - Registration OTP");
        assertThat(readHtml(mimeMessage)).contains("654321", "15 minutes", "Do not share this OTP");
        verify(mailSender).send(mimeMessage);
    }

    private String readHtml(MimeMessage message) throws Exception {
        Object content = message.getContent();
        if (content instanceof Multipart multipart) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart part = multipart.getBodyPart(i);
                Object partContent = part.getContent();
                if (partContent instanceof String text) result.append(text);
                else if (partContent instanceof Multipart nested) {
                    for (int j = 0; j < nested.getCount(); j++)
                        result.append(nested.getBodyPart(j).getContent());
                }
            }
            return result.toString();
        }
        return String.valueOf(content);
    }
}
