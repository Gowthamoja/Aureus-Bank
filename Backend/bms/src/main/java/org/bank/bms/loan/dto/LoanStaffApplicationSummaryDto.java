package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LoanStaffApplicationSummaryDto(
        UUID id,
        String customerName,
        LoanType loanType,
        BigDecimal requestedAmount,
        Integer tenureMonths,
        LoanStatus status,
        OffsetDateTime appliedAt
) {
}
