
package org.bank.bms.analytics.service;

import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.analytics.dto.DashboardOverviewDto;
import org.bank.bms.analytics.dto.MonthlyTransactionMetricDto;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.kyc.repository.KycSubmissionRepository;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsService {

    private static final ZoneId IST_ZONE =
            ZoneId.of("Asia/Kolkata");

    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LoanRepository loanRepository;
    private final KycSubmissionRepository kycSubmissionRepository;

    public AnalyticsService(
            UserRepository userRepository,
            EmployeeRepository employeeRepository,
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            LoanRepository loanRepository,
            KycSubmissionRepository kycSubmissionRepository
    ) {
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.loanRepository = loanRepository;
        this.kycSubmissionRepository = kycSubmissionRepository;
    }

    @Transactional(readOnly = true)
    public DashboardOverviewDto getDashboardOverview() {

        long totalCustomers = userRepository.countByRole("CUSTOMER");
        long totalEmployees = employeeRepository.countByStatus("ACTIVE");

        long totalAccounts = accountRepository.count();
        long activeAccounts =
                accountRepository.countByStatus(AccountStatus.ACTIVE);

        long totalTransactions = transactionRepository.count();

        BigDecimal totalTransactionVolume =
                transactionRepository.sumTotalTransactionVolume();

        long completedTransactions =
                transactionRepository.countByStatus(
                        TransactionStatus.COMPLETED
                );

        long pendingTransactions =
                transactionRepository.countByStatus(
                        TransactionStatus.PENDING
                );

        long failedTransactions =
                transactionRepository.countByStatus(
                        TransactionStatus.FAILED
                );

        YearMonth currentMonth = YearMonth.now(IST_ZONE);

        OffsetDateTime monthStart = currentMonth
                .atDay(1)
                .atStartOfDay(IST_ZONE)
                .toOffsetDateTime();

        OffsetDateTime nextMonthStart = currentMonth
                .plusMonths(1)
                .atDay(1)
                .atStartOfDay(IST_ZONE)
                .toOffsetDateTime();

        BigDecimal monthlyTransactionVolume =
                transactionRepository.sumMonthlyTransactionVolume(
                        monthStart,
                        nextMonthStart
                );

        List<MonthlyTransactionMetricDto> monthlyAnalytics =
                getMonthlyTransactionAnalytics(currentMonth);

        BigDecimal totalDepositAmount =
                transactionRepository.sumTotalDepositAmount();

        BigDecimal totalWithdrawalAmount =
                transactionRepository.sumTotalWithdrawalAmount();

        BigDecimal totalTransferAmount =
                transactionRepository.sumTotalTransferAmount();

        long totalLoans = loanRepository.count();

        BigDecimal totalDisbursedLoanAmount =
                loanRepository.sumTotalDisbursedLoanAmount();

        BigDecimal totalOutstandingLoanPrincipal =
                loanRepository.sumTotalOutstandingLoanPrincipal();

        long pendingKycSubmissions =
                kycSubmissionRepository.countByStatus("PENDING");

        return DashboardOverviewDto.builder()
                .totalCustomers(totalCustomers)
                .totalEmployees(totalEmployees)
                .totalAccounts(totalAccounts)
                .activeAccounts(activeAccounts)
                .totalTransactions(totalTransactions)
                .totalTransactionVolume(
                        zeroIfNull(totalTransactionVolume)
                )
                .completedTransactions(completedTransactions)
                .pendingTransactions(pendingTransactions)
                .failedTransactions(failedTransactions)
                .monthlyTransactionVolume(
                        zeroIfNull(monthlyTransactionVolume)
                )
                .monthlyTransactionAnalytics(monthlyAnalytics)
                .totalDepositAmount(zeroIfNull(totalDepositAmount))
                .totalWithdrawalAmount(zeroIfNull(totalWithdrawalAmount))
                .totalTransferAmount(zeroIfNull(totalTransferAmount))
                .totalLoans(totalLoans)
                .totalDisbursedLoanAmount(
                        zeroIfNull(totalDisbursedLoanAmount)
                )
                .totalOutstandingLoanPrincipal(
                        zeroIfNull(totalOutstandingLoanPrincipal)
                )
                .pendingKycSubmissions(pendingKycSubmissions)
                .build();
    }

    private List<MonthlyTransactionMetricDto> getMonthlyTransactionAnalytics(
            YearMonth currentMonth
    ) {
        YearMonth firstMonth = currentMonth.minusMonths(11);

        OffsetDateTime startDate = firstMonth
                .atDay(1)
                .atStartOfDay(IST_ZONE)
                .toOffsetDateTime();

        OffsetDateTime endDate = currentMonth
                .plusMonths(1)
                .atDay(1)
                .atStartOfDay(IST_ZONE)
                .toOffsetDateTime();

        List<Object[]> rows =
                transactionRepository.findMonthlyTransactionAnalytics(
                        startDate,
                        endDate
                );

        Map<String, MonthlyTransactionMetricDto> monthlyData =
                new HashMap<>();

        for (Object[] row : rows) {
            String month = (String) row[0];

            BigDecimal volume = row[1] instanceof BigDecimal amount
                    ? amount
                    : BigDecimal.ZERO;

            long transactionCount = ((Number) row[2]).longValue();

            monthlyData.put(
                    month,
                    new MonthlyTransactionMetricDto(
                            month,
                            volume,
                            transactionCount
                    )
            );
        }

        List<MonthlyTransactionMetricDto> result =
                new ArrayList<>(12);

        for (int i = 0; i < 12; i++) {
            YearMonth month = firstMonth.plusMonths(i);
            String monthKey = month.toString();

            result.add(
                    monthlyData.getOrDefault(
                            monthKey,
                            new MonthlyTransactionMetricDto(
                                    monthKey,
                                    BigDecimal.ZERO,
                                    0
                            )
                    )
            );
        }

        return result;
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
