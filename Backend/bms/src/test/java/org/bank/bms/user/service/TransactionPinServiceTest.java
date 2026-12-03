
package org.bank.bms.user.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.event.PinLockedEvent;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionPinServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private AuditLogService auditLogService;

    private TransactionPinService transactionPinService;

    @BeforeEach
    void setUp() {
        transactionPinService = new TransactionPinService(
                customerRepository,
                eventPublisher,
                auditLogService
        );
    }

    @Test
    void setupPin_shouldEncodePinAndResetFailedAttempts() {
        Customer customer = customerWithId();

        customer.setPinFailedAttempts(2);
        customer.setPinLockedUntil(OffsetDateTime.now().plusHours(2));

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        transactionPinService.setupPin(customer, "123456");

        assertNotNull(customer.getTransactionPinHash());
        assertNotEquals("123456", customer.getTransactionPinHash());

        assertTrue(
                new BCryptPasswordEncoder().matches(
                        "123456",
                        customer.getTransactionPinHash()
                )
        );

        assertEquals(0, customer.getPinFailedAttempts());
        assertNull(customer.getPinLockedUntil());

        verify(customerRepository).saveAndFlush(customer);
    }

    @Test
    void setupPin_shouldRejectInvalidPinWithoutAccessingRepository() {
        Customer customer = customerWithId();

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionPinService.setupPin(customer, "12")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionPinService.setupPin(customer, "abcd")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionPinService.setupPin(customer, null)
        );

        verifyNoInteractions(customerRepository);
    }

    @Test
    void setupPin_shouldRejectWhenPinAlreadyExists() {
        Customer customer = customerWithId();
        customer.setTransactionPinHash("existing-hash");

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(
                IllegalStateException.class,
                () -> transactionPinService.setupPin(customer, "123456")
        );

        verify(customerRepository, never()).save(any());
    }

    @Test
    void setupPin_shouldThrowNotFound_whenCustomerDoesNotExist() {
        Customer customer = customerWithId();

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> transactionPinService.setupPin(customer, "123456")
        );
    }

    @Test
    void validatePin_shouldThrow_whenPinHasNotBeenConfigured() {
        Customer customer = customerWithId();

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(
                IllegalStateException.class,
                () -> transactionPinService.validatePin(
                        customer.getId(),
                        "123456"
                )
        );
    }

    @Test
    void validatePin_shouldThrow_whenPinIsCurrentlyLocked() {
        Customer customer = customerWithId();

        customer.setTransactionPinHash(
                new BCryptPasswordEncoder().encode("123456")
        );

        customer.setPinLockedUntil(OffsetDateTime.now().plusHours(1));

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(
                IllegalStateException.class,
                () -> transactionPinService.validatePin(
                        customer.getId(),
                        "123456"
                )
        );

        verify(customerRepository, never()).saveAndFlush(any());
    }

    @Test
    void validatePin_shouldIncrementFailedAttempts_whenPinIsIncorrect() {
        Customer customer = customerWithId();

        customer.setTransactionPinHash(
                new BCryptPasswordEncoder().encode("123456")
        );

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionPinService.validatePin(
                        customer.getId(),
                        "9999"
                )
        );

        assertEquals(1, customer.getPinFailedAttempts());

        verify(customerRepository).saveAndFlush(customer);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void validatePin_shouldLockPinAndPublishEvent_afterThirdFailedAttempt() {
        Customer customer = customerWithId();

        User user = new User(
                "customer-subject",
                "customer@example.com"
        );

        customer.setUser(user);
        customer.setFirstName("John");

        customer.setTransactionPinHash(
                new BCryptPasswordEncoder().encode("123456")
        );

        customer.setPinFailedAttempts(2);

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(
                IllegalStateException.class,
                () -> transactionPinService.validatePin(
                        customer.getId(),
                        "9999"
                )
        );

        assertEquals(3, customer.getPinFailedAttempts());
        assertNotNull(customer.getPinLockedUntil());

        assertTrue(
                customer.getPinLockedUntil().isAfter(OffsetDateTime.now())
        );

        verify(customerRepository).saveAndFlush(customer);
        verify(eventPublisher).publishEvent(any(PinLockedEvent.class));
    }

    @Test
    void validatePin_shouldResetFailedAttempts_whenCorrectPinIsEntered() {
        Customer customer = customerWithId();

        customer.setTransactionPinHash(
                new BCryptPasswordEncoder().encode("123456")
        );

        customer.setPinFailedAttempts(2);

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertDoesNotThrow(
                () -> transactionPinService.validatePin(
                        customer.getId(),
                        "123456"
                )
        );

        assertEquals(0, customer.getPinFailedAttempts());
        assertNull(customer.getPinLockedUntil());

        verify(customerRepository).saveAndFlush(customer);
    }

    @Test
    void setupPin_shouldReplaceExistingPinWhenStaffResetIsPending() {
        Customer customer = customerWithId();
        customer.setTransactionPinHash(null);
        customer.setPinResetRequired(true);
        customer.setUser(new User("customer-subject", "customer@example.com"));
        customer.setPinFailedAttempts(2);
        customer.setPinLockedUntil(OffsetDateTime.now().plusHours(2));

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        transactionPinService.setupPin(customer, "654321", "127.0.0.1");

        assertNotNull(customer.getTransactionPinHash());
        assertTrue(new BCryptPasswordEncoder().matches(
                "654321", customer.getTransactionPinHash()));
        assertFalse(customer.isPinResetRequired());
        assertEquals(0, customer.getPinFailedAttempts());
        assertNull(customer.getPinLockedUntil());
        verify(customerRepository).saveAndFlush(customer);
        verify(auditLogService).logAction(
                eq("customer-subject"),
                eq("CUSTOMER_PIN_RESET_COMPLETED"),
                eq("CUSTOMER"),
                eq(customer.getId()),
                contains("successfully configured"),
                eq("127.0.0.1")
        );
    }

    @Test
    void validatePin_shouldRejectWhileStaffResetIsPending() {
        Customer customer = customerWithId();
        customer.setPinResetRequired(true);
        customer.setTransactionPinHash(null);

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> transactionPinService.validatePin(customer.getId(), "123456")
        );

        assertTrue(exception.getMessage().contains("reset is pending"));
        verify(customerRepository, never()).saveAndFlush(any());
    }

    @Test
    void lockPinStateForTransaction_shouldRejectWhenResetIsPending() {
        Customer customer = customerWithId();
        customer.setPinResetRequired(true);

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(IllegalStateException.class, () ->
                transactionPinService.lockPinStateForTransaction(customer.getId()));
    }

    @Test
    void lockPinStateForTransaction_shouldKeepCustomerRowLockedWhenPinIsUsable() {
        Customer customer = customerWithId();
        customer.setTransactionPinHash("bcrypt-hash");

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertDoesNotThrow(() ->
                transactionPinService.lockPinStateForTransaction(customer.getId()));
        verify(customerRepository).findByIdForUpdate(customer.getId());
    }

    @Test
    void authorizePinReset_shouldInvalidateOldPinAndAuditAction() {
        Customer customer = customerWithId();
        customer.setTransactionPinHash("old-hash");
        customer.setPinFailedAttempts(2);
        customer.setPinLockedUntil(OffsetDateTime.now().plusHours(1));

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        transactionPinService.authorizePinReset(
                customer.getId(), "staff-subject", "Customer requested reset", "127.0.0.1"
        );

        assertNull(customer.getTransactionPinHash());
        assertTrue(customer.isPinResetRequired());
        assertEquals(0, customer.getPinFailedAttempts());
        assertNull(customer.getPinLockedUntil());
        verify(customerRepository).saveAndFlush(customer);
        verify(auditLogService).logAction(
                eq("staff-subject"),
                eq("CUSTOMER_PIN_RESET_AUTHORIZED"),
                eq("CUSTOMER"),
                eq(customer.getId()),
                contains("Customer requested reset"),
                eq("127.0.0.1")
        );
    }

    @Test
    void authorizePinReset_shouldRejectWhenResetAlreadyPending() {
        Customer customer = customerWithId();
        customer.setPinResetRequired(true);

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        assertThrows(IllegalStateException.class, () ->
                transactionPinService.authorizePinReset(
                        customer.getId(), "staff-subject", "Retry", "127.0.0.1"
                ));

        verify(customerRepository, never()).saveAndFlush(any());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void unlockPin_shouldResetAttemptsAndLockAndWriteAuditLog() {
        Customer customer = customerWithId();

        customer.setPinFailedAttempts(3);
        customer.setPinLockedUntil(OffsetDateTime.now().plusHours(24));

        when(customerRepository.findByIdForUpdate(customer.getId()))
                .thenReturn(Optional.of(customer));

        transactionPinService.unlockPin(
                customer.getId(),
                "staff-subject",
                "127.0.0.1"
        );

        assertEquals(0, customer.getPinFailedAttempts());
        assertNull(customer.getPinLockedUntil());

        verify(customerRepository).saveAndFlush(customer);

        verify(auditLogService).logAction(
                eq("staff-subject"),
                eq("CUSTOMER_PIN_UNLOCKED"),
                eq("CUSTOMER"),
                eq(customer.getId()),
                contains(customer.getId().toString()),
                eq("127.0.0.1")
        );
    }

    @Test
    void unlockPin_shouldThrowNotFound_whenCustomerDoesNotExist() {
        UUID customerId = UUID.randomUUID();

        when(customerRepository.findByIdForUpdate(customerId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> transactionPinService.unlockPin(
                        customerId,
                        "staff-subject",
                        "127.0.0.1"
                )
        );

        verifyNoInteractions(auditLogService);
    }

    private Customer customerWithId() {
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setPinFailedAttempts(0);
        return customer;
    }
}
