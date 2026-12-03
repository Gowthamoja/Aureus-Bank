package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LoanDelinquencySummaryDto(
        UUID loanId,
        UUID customerId,
        String customerName,
        String customerEmail,
        LoanType loanType,
        BigDecimal approvedAmount,
        BigDecimal outstandingPrincipal,
        int overdueEmiCount,
        BigDecimal overdueAmount,
        LocalDate oldestOverdueDueDate,
        long daysPastDue,
        String delinquencyStage,
        LoanStatus loanStatus
) {
}
