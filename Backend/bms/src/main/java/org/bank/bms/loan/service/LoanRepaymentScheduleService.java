package org.bank.bms.loan.service;

import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanRepaymentSchedule;
import org.bank.bms.loan.repository.LoanRepaymentScheduleRepository;
import org.bank.bms.loan.dto.LoanRepaymentScheduleResponseDto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.UUID;
import java.util.List;

@Service
public class LoanRepaymentScheduleService {

    private final LoanRepaymentScheduleRepository scheduleRepository;

    @Value("${banking.loan.delinquency.zone:Asia/Kolkata}")
    private String bankingTimeZone = "Asia/Kolkata";

    public LoanRepaymentScheduleService(
            LoanRepaymentScheduleRepository scheduleRepository
    ) {
        this.scheduleRepository = scheduleRepository;
    }

    @Transactional
    public void generateSchedule(Loan loan) {

        // Prevent generating the schedule more than once
        List<LoanRepaymentSchedule> existingSchedules =
                scheduleRepository
                        .findByLoanIdOrderByEmiNumberAsc(loan.getId());

        if (!existingSchedules.isEmpty()) {
            throw new RuntimeException(
                    "Repayment schedule already exists for this loan");
        }

        // Start with the approved loan principal
        BigDecimal remainingPrincipal = loan.getApprovedAmount();

        // Calculate the monthly interest rate
        BigDecimal monthlyRate = loan.getAnnualInterestRate()
                .divide(
                        BigDecimal.valueOf(1200),
                        10,
                        RoundingMode.HALF_UP
                );

        // Get the approved EMI amount
        BigDecimal emi = loan.getEmiAmount();

        // Store the original disbursement date
        LocalDate disbursementDate = loan.getDisbursedAt()
                .atZoneSameInstant(ZoneId.of(bankingTimeZone))
                .toLocalDate();

        List<LoanRepaymentSchedule> schedules = new ArrayList<>();

        for (int i = 1; i <= loan.getTenureMonths(); i++) {

            // Calculate this month's interest
            BigDecimal interestDue = remainingPrincipal
                    .multiply(monthlyRate)
                    .setScale(2, RoundingMode.HALF_UP);

            // Calculate the principal portion of this EMI
            BigDecimal principalDue = emi.subtract(interestDue);

            // Adjust the final EMI to clear the remaining principal
            if (i == loan.getTenureMonths()
                    || principalDue.compareTo(remainingPrincipal) >= 0) {

                principalDue = remainingPrincipal;

                emi = principalDue.add(interestDue);
            }

            // Reduce the remaining principal
            remainingPrincipal = remainingPrincipal
                    .subtract(principalDue)
                    .setScale(2, RoundingMode.HALF_UP);

            // Create the schedule row
            LoanRepaymentSchedule schedule =
                    new LoanRepaymentSchedule();

            schedule.setLoan(loan);
            schedule.setEmiNumber(i);

            // Calculate due date from the original disbursement date
            schedule.setDueDate(
                    disbursementDate.plusMonths(i)
            );

            schedule.setScheduledEmi(emi);
            schedule.setPrincipalDue(principalDue);
            schedule.setInterestDue(interestDue);

            schedules.add(schedule);
        }

        // Save all EMI schedule rows
        scheduleRepository.saveAll(schedules);
    }

    @Transactional(readOnly = true)
    public List<LoanRepaymentScheduleResponseDto> getSchedule(UUID loanId) {

        return scheduleRepository
                .findByLoanIdOrderByEmiNumberAsc(loanId)
                .stream()
                .map(schedule -> new LoanRepaymentScheduleResponseDto(
                        schedule.getId(),
                        schedule.getLoan().getId(),
                        schedule.getEmiNumber(),
                        schedule.getDueDate(),
                        schedule.getScheduledEmi(),
                        schedule.getPrincipalDue(),
                        schedule.getInterestDue(),
                        schedule.getStatus(),
                        schedule.getPaidAt()
                ))
                .toList();
    }

}