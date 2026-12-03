package org.bank.bms.loan.dto;

import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LoanStaffApplicationDetailsDto(
        UUID id,
        UUID customerId,
        String customerName,
        String customerEmail,
        String customerPhone,
        UUID disbursementAccountId,
        String maskedDisbursementAccountNumber,
        AccountType disbursementAccountType,
        AccountStatus disbursementAccountStatus,
        LoanType loanType,
        BigDecimal requestedAmount,
        BigDecimal approvedAmount,
        BigDecimal annualInterestRate,
        Integer tenureMonths,
        BigDecimal emiAmount,
        BigDecimal outstandingAmount,
        LoanStatus status,
        String purpose,
        String rejectionReason,
        OffsetDateTime appliedAt,
        OffsetDateTime reviewedAt,
        OffsetDateTime disbursedAt
) {
}
