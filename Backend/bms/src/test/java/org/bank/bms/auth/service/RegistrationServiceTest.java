package org.bank.bms.auth.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.auth.dto.RegistrationRequestDto;
import org.bank.bms.auth.dto.ResendRegistrationOtpRequestDto;
import org.bank.bms.auth.dto.VerifyRegistrationOtpRequestDto;
import org.bank.bms.auth.entity.PendingRegistration;
import org.bank.bms.auth.repository.PendingRegistrationRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.notification.event.RegistrationOtpGeneratedEvent;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock private KeycloakUserService keycloakUserService;
    @Mock private UserRepository userRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private PendingRegistrationRepository pendingRegistrationRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private TransactionStatus transactionStatus;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private RegistrationService registrationService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(transactionStatus);

        registrationService = new RegistrationService(
                keycloakUserService,
                userRepository,
                customerRepository,
                pendingRegistrationRepository,
                auditLogService,
                eventPublisher,
                transactionManager
        );
    }

    @Test
    void initiateRegistration_savesHashedCredentialsAndPublishesOtpEvent() {
        RegistrationRequestDto request = new RegistrationRequestDto(
                " TEST@example.com ", "Password123", "Test", "Customer"
        );

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("test@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.empty());

        registrationService.initiateRegistration(request);

        var pendingCaptor = org.mockito.ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository).save(pendingCaptor.capture());

        PendingRegistration saved = pendingCaptor.getValue();
        assertEquals("test@example.com", saved.getEmail());
        assertTrue(passwordEncoder.matches("Password123", saved.getPasswordHash()));
        assertNotEquals("Password123", saved.getPasswordHash());
        assertEquals(0, saved.getAttempts());
        assertTrue(saved.getExpiresAt().isAfter(OffsetDateTime.now()));

        var eventCaptor = org.mockito.ArgumentCaptor.forClass(RegistrationOtpGeneratedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals("test@example.com", eventCaptor.getValue().userEmail());
        assertEquals(5, eventCaptor.getValue().validityInMinutes());
        assertTrue(eventCaptor.getValue().otpCode().matches("\\d{6}"));
    }

    @Test
    void initiateRegistration_throwsWhenEmailAlreadyExistsLocally() {
        RegistrationRequestDto request = new RegistrationRequestDto(
                "test@example.com", "Password123", "Test", "Customer"
        );
        when(userRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.of(new User("existing-subject", "test@example.com")));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> registrationService.initiateRegistration(request)
        );

        assertEquals("An account with this email already exists", exception.getMessage());
        verifyNoInteractions(keycloakUserService);
        verify(pendingRegistrationRepository, never()).save(any());
    }

    @Test
    void initiateRegistration_throwsWhenEmailAlreadyExistsInKeycloak() {
        RegistrationRequestDto request = new RegistrationRequestDto(
                "test@example.com", "Password123", "Test", "Customer"
        );
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("test@example.com")).thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> registrationService.initiateRegistration(request)
        );

        verify(pendingRegistrationRepository, never()).save(any());
    }

    @Test
    void initiateRegistration_enforcesExistingPendingRegistrationCooldown() {
        RegistrationRequestDto request = new RegistrationRequestDto(
                "test@example.com", "Password123", "Test", "Customer"
        );
        PendingRegistration pending = pendingRegistration(
                "test@example.com", "Password123", "123456",
                OffsetDateTime.now().plusMinutes(5),
                OffsetDateTime.now().plusSeconds(45)
        );

        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("test@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.of(pending));

        assertThrows(
                IllegalStateException.class,
                () -> registrationService.initiateRegistration(request)
        );

        verify(pendingRegistrationRepository, never()).save(any());
    }

    @Test
    void verifyRegistrationOtp_throwsWhenNoPendingRegistrationExists() {
        when(pendingRegistrationRepository.findByEmailForUpdate("test@example.com"))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> registrationService.verifyRegistrationOtp(
                        new VerifyRegistrationOtpRequestDto(
                                "test@example.com", "123456", "Password123"
                        ),
                        "127.0.0.1"
                )
        );
    }

    @Test
    void verifyRegistrationOtp_incrementsAttemptsWhenOtpIsIncorrect() {
        PendingRegistration pending = pendingRegistration(
                "test@example.com", "Password123", "123456",
                OffsetDateTime.now().plusMinutes(5),
                OffsetDateTime.now().plusSeconds(30)
        );
        when(pendingRegistrationRepository.findByEmailForUpdate("test@example.com"))
                .thenReturn(Optional.of(pending));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> registrationService.verifyRegistrationOtp(
                        new VerifyRegistrationOtpRequestDto(
                                "test@example.com", "999999", "Password123"
                        ),
                        "127.0.0.1"
                )
        );

        assertTrue(exception.getMessage().contains("Remaining attempts: 2"));
        assertEquals(1, pending.getAttempts());
        verify(pendingRegistrationRepository).saveAndFlush(pending);
        verifyNoInteractions(keycloakUserService);
    }

    @Test
    void verifyRegistrationOtp_deletesExpiredRegistration() {
        PendingRegistration pending = pendingRegistration(
                "test@example.com", "Password123", "123456",
                OffsetDateTime.now().minusMinutes(1),
                OffsetDateTime.now().minusSeconds(30)
        );
        when(pendingRegistrationRepository.findByEmailForUpdate("test@example.com"))
                .thenReturn(Optional.of(pending));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> registrationService.verifyRegistrationOtp(
                        new VerifyRegistrationOtpRequestDto(
                                "test@example.com", "123456", "Password123"
                        ),
                        "127.0.0.1"
                )
        );

        assertTrue(exception.getMessage().contains("OTP has expired"));
        verify(pendingRegistrationRepository).delete(pending);
        verifyNoInteractions(keycloakUserService);
    }

    @Test
    void verifyRegistrationOtp_provisionsLocalCustomerAndDeletesPendingRegistration() {
        PendingRegistration pending = pendingRegistration(
                "test@example.com", "Password123", "123456",
                OffsetDateTime.now().plusMinutes(5),
                OffsetDateTime.now().minusSeconds(1)
        );
        when(pendingRegistrationRepository.findByEmailForUpdate("test@example.com"))
                .thenReturn(Optional.of(pending));
        when(keycloakUserService.createUser(
                "test@example.com", "Password123", "Test", "Customer"
        )).thenReturn("keycloak-user-123");

        registrationService.verifyRegistrationOtp(
                new VerifyRegistrationOtpRequestDto(
                        "test@example.com", "123456", "Password123"
                ),
                "127.0.0.1"
        );

        verify(userRepository).saveAndFlush(any(User.class));
        verify(customerRepository).saveAndFlush(any(Customer.class));
        verify(auditLogService).logAction(
                eq("keycloak-user-123"),
                eq("CUSTOMER_REGISTERED"),
                eq("CUSTOMER"),
                any(),
                anyString(),
                eq("127.0.0.1")
        );
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
        verify(pendingRegistrationRepository).delete(pending);
    }

    @Test
    void resendRegistrationOtp_throwsWhenPendingRegistrationDoesNotExist() {
        when(pendingRegistrationRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> registrationService.resendRegistrationOtp(
                        new ResendRegistrationOtpRequestDto("test@example.com")
                )
        );
    }

    @Test
    void resendRegistrationOtp_updatesOtpAndPublishesNewEventAfterCooldown() {
        PendingRegistration pending = pendingRegistration(
                "test@example.com", "Password123", "123456",
                OffsetDateTime.now().plusMinutes(2),
                OffsetDateTime.now().minusSeconds(1)
        );
        pending.setAttempts(2);
        when(pendingRegistrationRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.of(pending));

        registrationService.resendRegistrationOtp(
                new ResendRegistrationOtpRequestDto("test@example.com")
        );

        assertEquals(0, pending.getAttempts());
        assertTrue(pending.getExpiresAt().isAfter(OffsetDateTime.now()));
        assertTrue(pending.getResendCooldownUntil().isAfter(OffsetDateTime.now()));
        assertFalse(passwordEncoder.matches("123456", pending.getOtpHash()));

        verify(pendingRegistrationRepository).save(pending);
        var eventCaptor = org.mockito.ArgumentCaptor.forClass(RegistrationOtpGeneratedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertTrue(eventCaptor.getValue().otpCode().matches("\\d{6}"));
    }

    private PendingRegistration pendingRegistration(
            String email,
            String password,
            String otp,
            OffsetDateTime expiresAt,
            OffsetDateTime cooldownUntil
    ) {
        return new PendingRegistration(
                email,
                passwordEncoder.encode(password),
                "Test",
                "Customer",
                passwordEncoder.encode(otp),
                expiresAt,
                cooldownUntil
        );
    }
}
