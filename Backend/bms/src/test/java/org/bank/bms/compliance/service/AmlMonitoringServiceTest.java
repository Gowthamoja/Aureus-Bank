package org.bank.bms.compliance.service;

import org.bank.bms.account.entity.Account;
import org.bank.bms.compliance.entity.AmlAlertType;
import org.bank.bms.compliance.entity.AmlInvestigationCase;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.repository.AmlCaseActivityRepository;
import org.bank.bms.compliance.repository.AmlInvestigationCaseRepository;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AmlMonitoringServiceTest {

    @Mock
    TransactionRepository transactionRepository;

    @Mock
    ComplianceAlertRepository alertRepository;

    @Mock
    AmlInvestigationCaseRepository caseRepository;

    @Mock
    AmlCaseActivityRepository activityRepository;

    @Mock
    CustomerRepository customerRepository;

    private AmlMonitoringService service;
    private UUID transactionId;
    private UUID customerId;
    private Customer customer;
    private Transaction transaction;

    @BeforeEach
    void setUp() {
        service = new AmlMonitoringService(
                transactionRepository,
                alertRepository,
                caseRepository,
                activityRepository,
                customerRepository
        );

        transactionId = UUID.randomUUID();
        customerId = UUID.randomUUID();

        User user = new User("subject", "customer@example.com");
        customer = new Customer(
                user, "Asha", "Rao", null, null, null, null, null
        );
        customer.setId(customerId);

        Account to = new Account();
        to.setCustomer(customer);

        transaction = new Transaction();
        transaction.setId(transactionId);
        transaction.setTransactionType(TransactionType.DEPOSIT);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setAmount(new BigDecimal("1000.00"));
        transaction.setToAccount(to);
        transaction.setCompletedAt(OffsetDateTime.now());
    }

    private void stubCustomerLock() {
        when(customerRepository.findByIdForUpdate(customerId))
                .thenReturn(Optional.of(customer));
    }

    @Test
    void evaluateCompletedTransaction_shouldIgnoreMissingTransaction() {
        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.empty());

        service.evaluateCompletedTransaction(transactionId);

        verifyNoInteractions(alertRepository);
        verifyNoInteractions(customerRepository);
    }

    @Test
    void evaluateCompletedTransaction_shouldIgnoreNonCompletedTransaction() {
        transaction.setStatus(TransactionStatus.PENDING);
        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.of(transaction));

        service.evaluateCompletedTransaction(transactionId);

        verifyNoInteractions(alertRepository);
        verifyNoInteractions(customerRepository);
    }

    @Test
    void evaluateCompletedTransaction_shouldIgnoreLoanTransactions() {
        transaction.setTransactionType(TransactionType.LOAN_REPAYMENT);
        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.of(transaction));

        service.evaluateCompletedTransaction(transactionId);

        verifyNoInteractions(alertRepository);
        verifyNoInteractions(customerRepository);
    }

    @Test
    void evaluateCompletedTransaction_shouldCreateAllThreeAlertsWhenAllRulesMatch() {
        stubCustomerLock();

        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.of(transaction));
        when(transactionRepository.sumCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(new BigDecimal("1200000"));
        when(transactionRepository.countCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(12L);
        when(transactionRepository.sumCompletedIncomingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(new BigDecimal("350000"));
        when(transactionRepository.sumCompletedOutgoingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(new BigDecimal("325000"));

        when(alertRepository.existsByCustomer_IdAndTriggeringTransaction_IdAndAlertType(
                eq(customerId), eq(transactionId), any(AmlAlertType.class)
        )).thenReturn(false);

        // The first alert creates the case; subsequent alerts must reuse it.
        AtomicReference<AmlInvestigationCase> activeCase = new AtomicReference<>();

        when(caseRepository.findFirstByCustomer_IdAndStatusInOrderByCreatedAtDesc(
                eq(customerId), anyList()
        )).thenAnswer(invocation -> Optional.ofNullable(activeCase.get()));

        when(caseRepository.saveAndFlush(any(AmlInvestigationCase.class)))
                .thenAnswer(invocation -> {
                    AmlInvestigationCase saved = invocation.getArgument(0);
                    saved.setId(UUID.randomUUID());
                    activeCase.set(saved);
                    return saved;
                });

        // Spring Data JPA returns the saved entity; make the mock behave likewise.
        when(alertRepository.save(any(ComplianceAlert.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.evaluateCompletedTransaction(transactionId);

        ArgumentCaptor<ComplianceAlert> captor =
                ArgumentCaptor.forClass(ComplianceAlert.class);

        verify(alertRepository, times(3)).save(captor.capture());

        assertThat(captor.getAllValues())
                .extracting(ComplianceAlert::getAlertType)
                .containsExactlyInAnyOrder(
                        AmlAlertType.HIGH_CUMULATIVE_ACTIVITY,
                        AmlAlertType.HIGH_TRANSACTION_FREQUENCY,
                        AmlAlertType.RAPID_IN_OUT_MOVEMENT
                );

        assertThat(captor.getAllValues()).allSatisfy(alert -> {
            assertThat(alert.getCustomer()).isSameAs(customer);
            assertThat(alert.getTriggeringTransaction()).isSameAs(transaction);
            assertThat(alert.getDescription()).isNotBlank();
            assertThat(alert.getInvestigationCase()).isSameAs(activeCase.get());
        });

        verify(caseRepository, times(1)).saveAndFlush(any(AmlInvestigationCase.class));
        verify(activityRepository, times(4)).save(any());
    }

    @Test
    void evaluateCompletedTransaction_shouldNotCreateDuplicateAlerts() {
        stubCustomerLock();

        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.of(transaction));
        when(transactionRepository.sumCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(new BigDecimal("1000000"));
        when(transactionRepository.countCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(1L);
        when(transactionRepository.sumCompletedIncomingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.sumCompletedOutgoingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(BigDecimal.ZERO);
        when(alertRepository.existsByCustomer_IdAndTriggeringTransaction_IdAndAlertType(
                customerId, transactionId, AmlAlertType.HIGH_CUMULATIVE_ACTIVITY
        )).thenReturn(true);

        service.evaluateCompletedTransaction(transactionId);

        verify(alertRepository, never()).save(any(ComplianceAlert.class));
        verifyNoInteractions(caseRepository);
        verifyNoInteractions(activityRepository);
    }

    @Test
    void evaluateCompletedTransaction_shouldEvaluateSameCustomerOnlyOnceForTransfer() {
        stubCustomerLock();

        Account from = new Account();
        from.setCustomer(customer);
        transaction.setTransactionType(TransactionType.TRANSFER);
        transaction.setFromAccount(from);

        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.of(transaction));
        when(transactionRepository.sumCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.countCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(0L);
        when(transactionRepository.sumCompletedIncomingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.sumCompletedOutgoingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(BigDecimal.ZERO);

        service.evaluateCompletedTransaction(transactionId);

        verify(transactionRepository, times(1))
                .countCompletedActivityByCustomerSince(eq(customerId), any(), any());
        verify(customerRepository, times(1)).findByIdForUpdate(customerId);
        verifyNoInteractions(alertRepository, caseRepository, activityRepository);
    }

    @Test
    void evaluateCompletedTransaction_shouldTreatNullAggregateAmountsAsZero() {
        stubCustomerLock();

        when(transactionRepository.findById(transactionId))
                .thenReturn(Optional.of(transaction));
        when(transactionRepository.sumCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(null);
        when(transactionRepository.countCompletedActivityByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(0L);
        when(transactionRepository.sumCompletedIncomingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(null);
        when(transactionRepository.sumCompletedOutgoingByCustomerSince(
                eq(customerId), any(), any()
        )).thenReturn(null);

        service.evaluateCompletedTransaction(transactionId);

        verify(alertRepository, never()).save(any(ComplianceAlert.class));
        verifyNoInteractions(caseRepository, activityRepository);
    }
}
