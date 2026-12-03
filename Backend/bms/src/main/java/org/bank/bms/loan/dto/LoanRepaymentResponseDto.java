package org.bank.bms.loan.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LoanRepaymentResponseDto(
        UUID id,
        UUID loanId,
        UUID transactionId,
        BigDecimal amount,
        BigDecimal principalPaid,
        BigDecimal interestPaid,
        BigDecimal lateFeePaid,
        BigDecimal outstandingBalance,
        OffsetDateTime repaymentDate
) {
}