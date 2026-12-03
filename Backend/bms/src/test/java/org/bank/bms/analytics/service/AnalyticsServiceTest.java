package org.bank.bms.analytics.service;

import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.analytics.dto.DashboardOverviewDto;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.kyc.repository.KycSubmissionRepository;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Mock private UserRepository userRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private LoanRepository loanRepository;
    @Mock private KycSubmissionRepository kycSubmissionRepository;

    @InjectMocks private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        lenient().when(userRepository.countByRole("CUSTOMER")).thenReturn(120L);
        lenient().when(employeeRepository.countByStatus("ACTIVE")).thenReturn(15L);
        lenient().when(accountRepository.count()).thenReturn(180L);
        lenient().when(accountRepository.countByStatus(AccountStatus.ACTIVE)).thenReturn(160L);
        lenient().when(transactionRepository.count()).thenReturn(900L);
        lenient().when(transactionRepository.sumTotalTransactionVolume()).thenReturn(new BigDecimal("987654.32"));
        lenient().when(transactionRepository.countByStatus(TransactionStatus.COMPLETED)).thenReturn(800L);
        lenient().when(transactionRepository.countByStatus(TransactionStatus.PENDING)).thenReturn(50L);
        lenient().when(transactionRepository.countByStatus(TransactionStatus.FAILED)).thenReturn(50L);
        lenient().when(transactionRepository.sumMonthlyTransactionVolume(any(), any())).thenReturn(new BigDecimal("125000.50"));
        lenient().when(transactionRepository.sumTotalDepositAmount()).thenReturn(new BigDecimal("400000.00"));
        lenient().when(transactionRepository.sumTotalWithdrawalAmount()).thenReturn(new BigDecimal("150000.00"));
        lenient().when(transactionRepository.sumTotalTransferAmount()).thenReturn(new BigDecimal("437654.32"));
        lenient().when(loanRepository.count()).thenReturn(40L);
        lenient().when(loanRepository.sumTotalDisbursedLoanAmount()).thenReturn(new BigDecimal("2000000.00"));
        lenient().when(loanRepository.sumTotalOutstandingLoanPrincipal()).thenReturn(new BigDecimal("1250000.00"));
        lenient().when(kycSubmissionRepository.countByStatus("PENDING")).thenReturn(7L);
    }

    @Test
    void getDashboardOverview_shouldAggregateEveryDashboardMetric() {
        DashboardOverviewDto dto = analyticsService.getDashboardOverview();

        assertThat(dto.getTotalCustomers()).isEqualTo(120);
        assertThat(dto.getTotalEmployees()).isEqualTo(15);
        assertThat(dto.getTotalAccounts()).isEqualTo(180);
        assertThat(dto.getActiveAccounts()).isEqualTo(160);
        assertThat(dto.getTotalTransactions()).isEqualTo(900);
        assertThat(dto.getTotalTransactionVolume()).isEqualByComparingTo("987654.32");
        assertThat(dto.getCompletedTransactions()).isEqualTo(800);
        assertThat(dto.getPendingTransactions()).isEqualTo(50);
        assertThat(dto.getFailedTransactions()).isEqualTo(50);
        assertThat(dto.getMonthlyTransactionVolume()).isEqualByComparingTo("125000.50");
        assertThat(dto.getTotalDepositAmount()).isEqualByComparingTo("400000.00");
        assertThat(dto.getTotalWithdrawalAmount()).isEqualByComparingTo("150000.00");
        assertThat(dto.getTotalTransferAmount()).isEqualByComparingTo("437654.32");
        assertThat(dto.getTotalLoans()).isEqualTo(40);
        assertThat(dto.getTotalDisbursedLoanAmount()).isEqualByComparingTo("2000000.00");
        assertThat(dto.getTotalOutstandingLoanPrincipal()).isEqualByComparingTo("1250000.00");
        assertThat(dto.getPendingKycSubmissions()).isEqualTo(7);
    }

    @Test
    void getDashboardOverview_shouldQueryCustomerCountUsingCustomerRole() {
        analyticsService.getDashboardOverview();
        verify(userRepository).countByRole("CUSTOMER");
    }

    @Test
    void getDashboardOverview_shouldCountOnlyActiveEmployees() {
        analyticsService.getDashboardOverview();
        verify(employeeRepository).countByStatus("ACTIVE");
    }

    @Test
    void getDashboardOverview_shouldCountAllAccounts() {
        analyticsService.getDashboardOverview();
        verify(accountRepository).count();
    }

    @Test
    void getDashboardOverview_shouldCountActiveAccountsUsingActiveStatus() {
        analyticsService.getDashboardOverview();
        verify(accountRepository).countByStatus(AccountStatus.ACTIVE);
    }

    @Test
    void getDashboardOverview_shouldCountAllTransactions() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).count();
    }

    @Test
    void getDashboardOverview_shouldRequestCompletedTransactionCount() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).countByStatus(TransactionStatus.COMPLETED);
    }

    @Test
    void getDashboardOverview_shouldRequestPendingTransactionCount() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).countByStatus(TransactionStatus.PENDING);
    }

    @Test
    void getDashboardOverview_shouldRequestFailedTransactionCount() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).countByStatus(TransactionStatus.FAILED);
    }

    @Test
    void getDashboardOverview_shouldUseCurrentCalendarMonthInIndianTimeZone() {
        ArgumentCaptor<OffsetDateTime> startCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<OffsetDateTime> endCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);

        analyticsService.getDashboardOverview();

        verify(transactionRepository).sumMonthlyTransactionVolume(startCaptor.capture(), endCaptor.capture());
        YearMonth expectedMonth = YearMonth.now(IST);
        OffsetDateTime expectedStart = expectedMonth.atDay(1).atStartOfDay(IST).toOffsetDateTime();
        OffsetDateTime expectedEnd = expectedMonth.plusMonths(1).atDay(1).atStartOfDay(IST).toOffsetDateTime();
        assertThat(startCaptor.getValue()).isEqualTo(expectedStart);
        assertThat(endCaptor.getValue()).isEqualTo(expectedEnd);
        assertThat(startCaptor.getValue().getOffset()).hasToString("+05:30");
        assertThat(endCaptor.getValue()).isAfter(startCaptor.getValue());
    }

    @Test
    void getDashboardOverview_shouldUseHalfOpenMonthlyRangeEndingAtNextMonthStart() {
        ArgumentCaptor<OffsetDateTime> endCaptor = ArgumentCaptor.forClass(OffsetDateTime.class);
        analyticsService.getDashboardOverview();
        verify(transactionRepository).sumMonthlyTransactionVolume(any(), endCaptor.capture());
        assertThat(endCaptor.getValue().toLocalDate()).isEqualTo(YearMonth.now(IST).plusMonths(1).atDay(1));
        assertThat(endCaptor.getValue().toLocalTime()).isEqualTo(java.time.LocalTime.MIDNIGHT);
    }

    @Test
    void getDashboardOverview_shouldRequestCompletedDepositTotal() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).sumTotalDepositAmount();
    }

    @Test
    void getDashboardOverview_shouldRequestCompletedWithdrawalTotal() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).sumTotalWithdrawalAmount();
    }

    @Test
    void getDashboardOverview_shouldRequestCompletedTransferTotal() {
        analyticsService.getDashboardOverview();
        verify(transactionRepository).sumTotalTransferAmount();
    }

    @Test
    void getDashboardOverview_shouldRequestTotalLoanCount() {
        analyticsService.getDashboardOverview();
        verify(loanRepository).count();
    }

    @Test
    void getDashboardOverview_shouldRequestTotalDisbursedLoanAmount() {
        analyticsService.getDashboardOverview();
        verify(loanRepository).sumTotalDisbursedLoanAmount();
    }

    @Test
    void getDashboardOverview_shouldRequestOutstandingLoanPrincipal() {
        analyticsService.getDashboardOverview();
        verify(loanRepository).sumTotalOutstandingLoanPrincipal();
    }

    @Test
    void getDashboardOverview_shouldCountPendingKycSubmissionsOnly() {
        analyticsService.getDashboardOverview();
        verify(kycSubmissionRepository).countByStatus("PENDING");
    }

    @Test
    void getDashboardOverview_shouldConvertNullTotalTransactionVolumeToZero() {
        when(transactionRepository.sumTotalTransactionVolume()).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getTotalTransactionVolume())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldConvertNullMonthlyVolumeToZero() {
        when(transactionRepository.sumMonthlyTransactionVolume(any(), any())).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getMonthlyTransactionVolume())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldConvertNullDepositTotalToZero() {
        when(transactionRepository.sumTotalDepositAmount()).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getTotalDepositAmount())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldConvertNullWithdrawalTotalToZero() {
        when(transactionRepository.sumTotalWithdrawalAmount()).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getTotalWithdrawalAmount())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldConvertNullTransferTotalToZero() {
        when(transactionRepository.sumTotalTransferAmount()).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getTotalTransferAmount())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldConvertNullDisbursedLoanAmountToZero() {
        when(loanRepository.sumTotalDisbursedLoanAmount()).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getTotalDisbursedLoanAmount())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldConvertNullOutstandingPrincipalToZero() {
        when(loanRepository.sumTotalOutstandingLoanPrincipal()).thenReturn(null);
        assertThat(analyticsService.getDashboardOverview().getTotalOutstandingLoanPrincipal())
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getDashboardOverview_shouldPreserveZeroAmounts() {
        when(transactionRepository.sumTotalTransactionVolume()).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.sumMonthlyTransactionVolume(any(), any())).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.sumTotalDepositAmount()).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.sumTotalWithdrawalAmount()).thenReturn(BigDecimal.ZERO);
        when(transactionRepository.sumTotalTransferAmount()).thenReturn(BigDecimal.ZERO);
        when(loanRepository.sumTotalDisbursedLoanAmount()).thenReturn(BigDecimal.ZERO);
        when(loanRepository.sumTotalOutstandingLoanPrincipal()).thenReturn(BigDecimal.ZERO);

        DashboardOverviewDto dto = analyticsService.getDashboardOverview();

        assertThat(dto.getTotalTransactionVolume()).isEqualByComparingTo("0");
        assertThat(dto.getMonthlyTransactionVolume()).isEqualByComparingTo("0");
        assertThat(dto.getTotalDepositAmount()).isEqualByComparingTo("0");
        assertThat(dto.getTotalWithdrawalAmount()).isEqualByComparingTo("0");
        assertThat(dto.getTotalTransferAmount()).isEqualByComparingTo("0");
        assertThat(dto.getTotalDisbursedLoanAmount()).isEqualByComparingTo("0");
        assertThat(dto.getTotalOutstandingLoanPrincipal()).isEqualByComparingTo("0");
    }

    @Test
    void getDashboardOverview_shouldPreserveLargeDecimalPrecision() {
        BigDecimal precise = new BigDecimal("12345678901234567890.123456789");
        when(transactionRepository.sumTotalTransactionVolume()).thenReturn(precise);
        assertThat(analyticsService.getDashboardOverview().getTotalTransactionVolume())
                .isEqualTo(precise);
    }

    @Test
    void getDashboardOverview_shouldReturnZeroCountsWhenRepositoriesReturnZero() {
        when(userRepository.countByRole("CUSTOMER")).thenReturn(0L);
        when(employeeRepository.countByStatus("ACTIVE")).thenReturn(0L);
        when(accountRepository.count()).thenReturn(0L);
        when(accountRepository.countByStatus(AccountStatus.ACTIVE)).thenReturn(0L);
        when(transactionRepository.count()).thenReturn(0L);
        when(transactionRepository.countByStatus(any())).thenReturn(0L);
        when(loanRepository.count()).thenReturn(0L);
        when(kycSubmissionRepository.countByStatus("PENDING")).thenReturn(0L);

        DashboardOverviewDto dto = analyticsService.getDashboardOverview();

        assertThat(dto.getTotalCustomers()).isZero();
        assertThat(dto.getTotalEmployees()).isZero();
        assertThat(dto.getTotalAccounts()).isZero();
        assertThat(dto.getActiveAccounts()).isZero();
        assertThat(dto.getTotalTransactions()).isZero();
        assertThat(dto.getCompletedTransactions()).isZero();
        assertThat(dto.getPendingTransactions()).isZero();
        assertThat(dto.getFailedTransactions()).isZero();
        assertThat(dto.getTotalLoans()).isZero();
        assertThat(dto.getPendingKycSubmissions()).isZero();
    }

    @Test
    void getDashboardOverview_shouldPropagateUserRepositoryFailure() {
        when(userRepository.countByRole("CUSTOMER")).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> analyticsService.getDashboardOverview())
                .isInstanceOf(IllegalStateException.class).hasMessage("database unavailable");
    }

    @Test
    void getDashboardOverview_shouldPropagateEmployeeRepositoryFailure() {
        when(employeeRepository.countByStatus("ACTIVE")).thenThrow(new IllegalStateException("employee query failed"));
        assertThatThrownBy(() -> analyticsService.getDashboardOverview())
                .isInstanceOf(IllegalStateException.class).hasMessage("employee query failed");
    }

    @Test
    void getDashboardOverview_shouldPropagateAccountRepositoryFailure() {
        when(accountRepository.count()).thenThrow(new IllegalStateException("account query failed"));
        assertThatThrownBy(() -> analyticsService.getDashboardOverview())
                .isInstanceOf(IllegalStateException.class).hasMessage("account query failed");
    }

    @Test
    void getDashboardOverview_shouldPropagateTransactionRepositoryFailure() {
        when(transactionRepository.sumTotalTransactionVolume()).thenThrow(new IllegalStateException("transaction query failed"));
        assertThatThrownBy(() -> analyticsService.getDashboardOverview())
                .isInstanceOf(IllegalStateException.class).hasMessage("transaction query failed");
    }

    @Test
    void getDashboardOverview_shouldPropagateLoanRepositoryFailure() {
        when(loanRepository.count()).thenThrow(new IllegalStateException("loan query failed"));
        assertThatThrownBy(() -> analyticsService.getDashboardOverview())
                .isInstanceOf(IllegalStateException.class).hasMessage("loan query failed");
    }

    @Test
    void getDashboardOverview_shouldPropagateKycRepositoryFailure() {
        when(kycSubmissionRepository.countByStatus("PENDING")).thenThrow(new IllegalStateException("kyc query failed"));
        assertThatThrownBy(() -> analyticsService.getDashboardOverview())
                .isInstanceOf(IllegalStateException.class).hasMessage("kyc query failed");
    }

    @Test
    void analyticsService_shouldDeclareReadOnlyTransaction() throws Exception {
        Transactional annotation = AnalyticsService.class
                .getMethod("getDashboardOverview").getAnnotation(Transactional.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.readOnly()).isTrue();
    }
}
