package org.bank.bms.auth.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.auth.dto.RegistrationRequestDto;
import org.bank.bms.auth.dto.ResendRegistrationOtpRequestDto;
import org.bank.bms.auth.dto.VerifyRegistrationOtpRequestDto;
import org.bank.bms.auth.entity.PendingRegistration;
import org.bank.bms.auth.repository.PendingRegistrationRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.notification.event.RegistrationOtpGeneratedEvent;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;

@Service
public class RegistrationService {

    private static final Logger logger =
            LoggerFactory.getLogger(RegistrationService.class);

    private final KeycloakUserService keycloakUserService;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final PendingRegistrationRepository pendingRegistrationRepository;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom;
    private final TransactionTemplate verificationTransactionTemplate;

    private static final int OTP_VALIDITY_MINUTES = 5;
    private static final int COOLDOWN_SECONDS = 60;
    private static final int MAX_OTP_ATTEMPTS = 3;

    public RegistrationService(
            KeycloakUserService keycloakUserService,
            UserRepository userRepository,
            CustomerRepository customerRepository,
            PendingRegistrationRepository pendingRegistrationRepository,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager
    ) {
        this.keycloakUserService = keycloakUserService;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.pendingRegistrationRepository = pendingRegistrationRepository;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
        this.passwordEncoder = new BCryptPasswordEncoder();
        this.secureRandom = new SecureRandom();

        this.verificationTransactionTemplate =
                new TransactionTemplate(transactionManager);

        this.verificationTransactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    @Transactional
    public void initiateRegistration(RegistrationRequestDto request) {

        String email = request.email().trim().toLowerCase();

        // 1. Check if email already exists locally
        if (userRepository.findByEmail(email).isPresent()) {
            throw new IllegalStateException(
                    "An account with this email already exists"
            );
        }

        // 2. Check if email already exists in Keycloak
        if (keycloakUserService.userExists(email)) {
            throw new IllegalStateException(
                    "An account with this email already exists"
            );
        }

        // 3. Enforce resend cooldown if an active pending registration exists
        pendingRegistrationRepository.findByEmail(email).ifPresent(pending -> {

            if (pending.getResendCooldownUntil().isAfter(OffsetDateTime.now())) {

                long remainingSeconds = java.time.Duration.between(
                        OffsetDateTime.now(),
                        pending.getResendCooldownUntil()
                ).getSeconds();

                throw new IllegalStateException(
                        "Please wait " + remainingSeconds
                                + " seconds before requesting a new OTP"
                );
            }

            pendingRegistrationRepository.delete(pending);
        });

        // 4. Generate 6-digit numeric OTP and set TTL timestamps
        String rawOtp = String.format(
                "%06d",
                secureRandom.nextInt(1_000_000)
        );

        String hashedOtp = passwordEncoder.encode(rawOtp);

        OffsetDateTime expiresAt =
                OffsetDateTime.now().plusMinutes(OTP_VALIDITY_MINUTES);

        OffsetDateTime cooldownUntil =
                OffsetDateTime.now().plusSeconds(COOLDOWN_SECONDS);

        // 5. Store the password as a BCrypt hash, not as plain text
        String hashedPassword = passwordEncoder.encode(request.password());

        PendingRegistration pendingRegistration = new PendingRegistration(
                email,
                hashedPassword,
                request.firstName(),
                request.lastName(),
                hashedOtp,
                expiresAt,
                cooldownUntil
        );

        pendingRegistrationRepository.save(pendingRegistration);

        // 6. Publish event for async email notification
        eventPublisher.publishEvent(
                new RegistrationOtpGeneratedEvent(
                        email,
                        rawOtp,
                        OTP_VALIDITY_MINUTES
                )
        );
    }

    public void verifyRegistrationOtp(
            VerifyRegistrationOtpRequestDto request,
            String ipAddress
    ) {

        String email = request.email().trim().toLowerCase();

        VerificationResult result =
                verificationTransactionTemplate.execute(status ->
                        verifyRegistrationOtpInTransaction(
                                email,
                                request,
                                ipAddress
                        )
                );

        // The transaction has committed before these exceptions are thrown.
        if (result == null) {
            return;
        }

        switch (result.errorType()) {

            case INVALID_OTP ->
                    throw new IllegalArgumentException(
                            "Invalid OTP or password. Remaining attempts: "
                                    + result.remainingAttempts()
                    );

            case EXPIRED ->
                    throw new IllegalStateException(
                            "OTP has expired. Please initiate registration again."
                    );

            case MAX_ATTEMPTS ->
                    throw new IllegalStateException(
                            "Maximum verification attempts exceeded. "
                                    + "Please initiate registration again."
                    );
        }
    }

    private VerificationResult verifyRegistrationOtpInTransaction(
            String email,
            VerifyRegistrationOtpRequestDto request,
            String ipAddress
    ) {

        // Lock the registration row to prevent concurrent verification
        PendingRegistration pending =
                pendingRegistrationRepository.findByEmailForUpdate(email)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "No active registration request found for this email"
                        ));

        // 1. Check OTP expiration
        if (!pending.getExpiresAt().isAfter(OffsetDateTime.now())) {

            pendingRegistrationRepository.delete(pending);

            return new VerificationResult(
                    VerificationError.EXPIRED,
                    0
            );
        }

        // 2. Check maximum attempt counter
        if (pending.getAttempts() >= MAX_OTP_ATTEMPTS) {

            pendingRegistrationRepository.delete(pending);

            return new VerificationResult(
                    VerificationError.MAX_ATTEMPTS,
                    0
            );
        }

        // 3. Validate both OTP and password
        boolean otpValid = passwordEncoder.matches(
                request.otpCode(),
                pending.getOtpHash()
        );

        boolean passwordValid = passwordEncoder.matches(
                request.password(),
                pending.getPasswordHash()
        );

        if (!otpValid || !passwordValid) {

            pending.setAttempts(pending.getAttempts() + 1);

            pendingRegistrationRepository.saveAndFlush(pending);

            int remainingAttempts =
                    MAX_OTP_ATTEMPTS - pending.getAttempts();

            return new VerificationResult(
                    VerificationError.INVALID_OTP,
                    remainingAttempts
            );
        }

        // 4. Provision identity in Keycloak using the original password
        // supplied in the verification request.
        String keycloakSubject = keycloakUserService.createUser(
                email,
                request.password(),
                pending.getFirstName(),
                pending.getLastName()
        );

        try {

            // 5. Create local User entity
            User user = new User(keycloakSubject, email);

            userRepository.saveAndFlush(user);

            // 6. Create local Customer profile
            Customer customer = new Customer(
                    user,
                    pending.getFirstName(),
                    pending.getLastName(),
                    null,
                    null,
                    null,
                    null,
                    null
            );

            customerRepository.saveAndFlush(customer);

            // 7. Audit log
            auditLogService.logAction(
                    keycloakSubject,
                    "CUSTOMER_REGISTERED",
                    "CUSTOMER",
                    customer.getId(),
                    "Customer completed email OTP verification and profile registration",
                    ipAddress
            );

            // 8. Publish welcome notification
            eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            user.getId(),
                            "Registration Successful",
                            "Welcome to our banking system! Your email has been verified and account created.",
                            NotificationType.GENERAL
                    )
            );

            // 9. Clean up pending registration record
            pendingRegistrationRepository.delete(pending);

        } catch (RuntimeException exception) {

            // Roll back Keycloak user creation if local DB save fails
            try {
                keycloakUserService.deleteUser(keycloakSubject);
            } catch (RuntimeException cleanupException) {

                logger.error(
                        "Could not remove Keycloak user {} after local registration failure",
                        keycloakSubject,
                        cleanupException
                );
            }

            throw exception;
        }

        return null;
    }

    @Transactional
    public void resendRegistrationOtp(
            ResendRegistrationOtpRequestDto request
    ) {

        String email = request.email().trim().toLowerCase();

        PendingRegistration pending =
                pendingRegistrationRepository.findByEmail(email)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "No pending registration found for this email"
                        ));

        // 1. Enforce 60-second cooldown period
        if (pending.getResendCooldownUntil().isAfter(OffsetDateTime.now())) {

            long remainingSeconds = java.time.Duration.between(
                    OffsetDateTime.now(),
                    pending.getResendCooldownUntil()
            ).getSeconds();

            throw new IllegalStateException(
                    "Please wait " + remainingSeconds
                            + " seconds before requesting a new OTP"
            );
        }

        // 2. Generate new OTP and refresh TTL and cooldown
        String rawOtp = String.format(
                "%06d",
                secureRandom.nextInt(1_000_000)
        );

        pending.setOtpHash(passwordEncoder.encode(rawOtp));
        pending.setAttempts(0);

        pending.setExpiresAt(
                OffsetDateTime.now().plusMinutes(OTP_VALIDITY_MINUTES)
        );

        pending.setResendCooldownUntil(
                OffsetDateTime.now().plusSeconds(COOLDOWN_SECONDS)
        );

        pendingRegistrationRepository.save(pending);

        // 3. Send email
        eventPublisher.publishEvent(
                new RegistrationOtpGeneratedEvent(
                        email,
                        rawOtp,
                        OTP_VALIDITY_MINUTES
                )
        );
    }

    private enum VerificationError {
        INVALID_OTP,
        EXPIRED,
        MAX_ATTEMPTS
    }

    private record VerificationResult(
            VerificationError errorType,
            int remainingAttempts
    ) {
    }
}
