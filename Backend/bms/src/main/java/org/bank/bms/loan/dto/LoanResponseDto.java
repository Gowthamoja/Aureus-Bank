package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LoanResponseDto(
        UUID id,
        UUID customerId,
        UUID disbursementAccountId,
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
        OffsetDateTime disbursedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}