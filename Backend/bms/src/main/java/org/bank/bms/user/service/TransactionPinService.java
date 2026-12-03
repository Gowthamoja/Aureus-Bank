package org.bank.bms.user.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.event.PinLockedEvent;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.repository.CustomerRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class TransactionPinService {

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;

    private static final int MAX_FAILED_ATTEMPTS = 3;

    public TransactionPinService(
            CustomerRepository customerRepository,
            ApplicationEventPublisher eventPublisher,
            AuditLogService auditLogService
    ) {
        this.customerRepository = customerRepository;
        this.eventPublisher = eventPublisher;
        this.auditLogService = auditLogService;
        this.passwordEncoder = new BCryptPasswordEncoder();
    }

    @Transactional
    public void setupPin(Customer customer, String rawPin) {
        setupPin(customer, rawPin, null);
    }

    @Transactional
    public void setupPin(Customer customer, String rawPin, String ipAddress) {

        if (rawPin == null || !rawPin.matches("^[0-9]{6}$")) {
            throw new IllegalArgumentException(
                    "Transaction PIN must contain exactly 6 digits"
            );
        }

        Customer lockedCustomer = customerRepository
                .findByIdForUpdate(customer.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        boolean completingAuthorizedReset = lockedCustomer.isPinResetRequired();

        if (lockedCustomer.getTransactionPinHash() != null
                && !completingAuthorizedReset) {
            throw new IllegalStateException(
                    "Transaction PIN has already been configured. Use the PIN change or authorized reset process instead."
            );
        }

        lockedCustomer.setTransactionPinHash(passwordEncoder.encode(rawPin));
        lockedCustomer.setPinFailedAttempts(0);
        lockedCustomer.setPinLockedUntil(null);
        lockedCustomer.setPinResetRequired(false);

        customerRepository.saveAndFlush(lockedCustomer);

        if (completingAuthorizedReset) {
            auditLogService.logAction(
                    lockedCustomer.getUser().getKeycloakSubject(),
                    "CUSTOMER_PIN_RESET_COMPLETED",
                    "CUSTOMER",
                    lockedCustomer.getId(),
                    "Customer successfully configured a new Transaction PIN after an authorized reset",
                    ipAddress
            );
        }
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            noRollbackFor = {
                    IllegalArgumentException.class,
                    IllegalStateException.class
            }
    )
    public void validatePin(UUID customerId, String rawPin) {

        Customer customer = customerRepository
                .findByIdForUpdate(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        if (customer.isPinResetRequired()) {
            throw new IllegalStateException(
                    "Transaction PIN reset is pending. Set up a new Transaction PIN before continuing."
            );
        }

        if (customer.getTransactionPinHash() == null) {
            throw new IllegalStateException(
                    "Transaction PIN has not been set up for this account"
            );
        }

        OffsetDateTime now = OffsetDateTime.now();

        // Reject PIN validation while the 24-hour lock is active.
        if (customer.getPinLockedUntil() != null
                && customer.getPinLockedUntil().isAfter(now)) {

            throw new IllegalStateException(
                    "Transaction PIN is locked due to 3 failed attempts. Please try again later."
            );
        }

        // Reset failed attempts when the 24-hour lock has expired.
        if (customer.getPinLockedUntil() != null
                && !customer.getPinLockedUntil().isAfter(now)) {

            customer.setPinFailedAttempts(0);
            customer.setPinLockedUntil(null);

            customerRepository.saveAndFlush(customer);
        }

        if (!passwordEncoder.matches(
                rawPin,
                customer.getTransactionPinHash()
        )) {

            int attempts = customer.getPinFailedAttempts() + 1;

            customer.setPinFailedAttempts(attempts);

            if (attempts >= MAX_FAILED_ATTEMPTS) {

                OffsetDateTime lockedUntil = now.plusHours(24);

                customer.setPinLockedUntil(lockedUntil);

                customerRepository.saveAndFlush(customer);

                eventPublisher.publishEvent(
                        new PinLockedEvent(
                                customer.getUser().getEmail(),
                                customer.getFirstName(),
                                lockedUntil
                        )
                );

                throw new IllegalStateException(
                        "Incorrect PIN. Transaction PIN has been locked for 24 hours due to 3 consecutive failed attempts."
                );
            }

            customerRepository.saveAndFlush(customer);

            int remaining = MAX_FAILED_ATTEMPTS - attempts;

            throw new IllegalArgumentException(
                    "Incorrect Transaction PIN. Remaining attempts: "
                            + remaining
            );
        }

        if (customer.getPinFailedAttempts() > 0
                || customer.getPinLockedUntil() != null) {

            customer.setPinFailedAttempts(0);
            customer.setPinLockedUntil(null);

            customerRepository.saveAndFlush(customer);
        }
    }

    /**
     * Re-acquires the customer row lock in the caller's banking transaction.
     * validatePin uses REQUIRES_NEW so failed-attempt counters survive a rolled-back
     * transaction. This second lock keeps reset authorization from racing with a
     * transaction after PIN validation has succeeded.
     */
    @Transactional
    public void lockPinStateForTransaction(UUID customerId) {
        Customer customer = customerRepository
                .findByIdForUpdate(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        if (customer.isPinResetRequired()
                || customer.getTransactionPinHash() == null) {
            throw new IllegalStateException(
                    "Transaction PIN setup is required before this operation can continue"
            );
        }

        OffsetDateTime now = OffsetDateTime.now();
        if (customer.getPinLockedUntil() != null
                && customer.getPinLockedUntil().isAfter(now)) {
            throw new IllegalStateException(
                    "Transaction PIN is locked. Please try again later."
            );
        }
    }

    @Transactional
    public void authorizePinReset(
            UUID customerId,
            String staffSubject,
            String reason,
            String ipAddress
    ) {
        Customer customer = customerRepository
                .findByIdForUpdate(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        if (customer.isPinResetRequired()) {
            throw new IllegalStateException(
                    "A Transaction PIN reset is already pending for this customer"
            );
        }

        // Invalidate the old credential immediately. The customer must set a new PIN.
        customer.setTransactionPinHash(null);
        customer.setPinResetRequired(true);
        customer.setPinFailedAttempts(0);
        customer.setPinLockedUntil(null);
        customerRepository.saveAndFlush(customer);

        auditLogService.logAction(
                staffSubject,
                "CUSTOMER_PIN_RESET_AUTHORIZED",
                "CUSTOMER",
                customer.getId(),
                "Transaction PIN reset authorized by bank staff. Reason: " + reason,
                ipAddress
        );
    }

    @Transactional
    public void unlockPin(
            UUID customerId,
            String staffSubject,
            String ipAddress
    ) {

        Customer customer = customerRepository
                .findByIdForUpdate(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        customer.setPinFailedAttempts(0);
        customer.setPinLockedUntil(null);

        customerRepository.saveAndFlush(customer);

        auditLogService.logAction(
                staffSubject,
                "CUSTOMER_PIN_UNLOCKED",
                "CUSTOMER",
                customer.getId(),
                "Transaction PIN unlocked by authorized staff for customer "
                        + customer.getId(),
                ipAddress
        );
    }
}
