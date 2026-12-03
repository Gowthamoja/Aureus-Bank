package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.RepaymentScheduleStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LoanRepaymentScheduleResponseDto(
        UUID scheduleId,
        UUID loanId,
        Integer emiNumber,
        LocalDate dueDate,
        BigDecimal scheduledEmi,
        BigDecimal principalDue,
        BigDecimal interestDue,
        RepaymentScheduleStatus status,
        OffsetDateTime paidAt
) {
}