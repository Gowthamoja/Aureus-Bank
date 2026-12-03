
package org.bank.bms.analytics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardOverviewDto {

    // General Metrics
    private long totalCustomers;
    private long totalEmployees;

    // Account Metrics
    private long totalAccounts;
    private long activeAccounts;

    // Transaction Metrics
    private long totalTransactions;
    private BigDecimal totalTransactionVolume;

    // Transaction Status Metrics
    private long completedTransactions;
    private long pendingTransactions;
    private long failedTransactions;

    // Monthly Transaction Metrics
    private BigDecimal monthlyTransactionVolume;
    private List<MonthlyTransactionMetricDto> monthlyTransactionAnalytics;

    // Transaction Type Metrics
    private BigDecimal totalDepositAmount;
    private BigDecimal totalWithdrawalAmount;
    private BigDecimal totalTransferAmount;

    // Loan Metrics
    private long totalLoans;
    private BigDecimal totalDisbursedLoanAmount;
    private BigDecimal totalOutstandingLoanPrincipal;

    // KYC Metrics
    private long pendingKycSubmissions;
}
