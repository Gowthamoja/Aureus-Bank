package org.bank.bms.loan.controller;

import org.bank.bms.loan.dto.ApplyLoanRequestDto;
import org.bank.bms.loan.dto.LoanResponseDto;
import org.bank.bms.loan.dto.LoanReviewRequestDto;
import org.bank.bms.loan.dto.LoanStaffApplicationSummaryDto;
import org.bank.bms.loan.dto.LoanStaffApplicationDetailsDto;
import org.bank.bms.loan.dto.LoanRepaymentRequestDto;
import org.bank.bms.loan.dto.LoanRepaymentResponseDto;
import org.bank.bms.loan.service.LoanService;
import org.bank.bms.transaction.dto.TransactionHistoryResponseDto;
import org.bank.bms.transaction.service.TransactionService;
import org.bank.bms.loan.dto.LoanRepaymentScheduleResponseDto;
import org.bank.bms.audit.util.AuditUtils;
import jakarta.servlet.http.HttpServletRequest;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.data.domain.Page;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/loans")
public class LoanController {

    private final LoanService loanService;
    private final TransactionService transactionService;

    public LoanController(
            LoanService loanService,
            TransactionService transactionService
    ) {
        this.loanService = loanService;
        this.transactionService = transactionService;
    }

    @PostMapping
    public LoanResponseDto applyForLoan(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ApplyLoanRequestDto request,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return loanService.applyForLoan(
                jwt.getSubject(),
                request,
                ipAddress
        );
    }

    @GetMapping("/staff/applications")
    public Page<LoanStaffApplicationSummaryDto> getStaffLoanApplications(
            @RequestParam(required = false) org.bank.bms.loan.entity.LoanStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return loanService.getStaffLoanApplications(status, search, page, size);
    }

    @GetMapping("/staff/applications/{loanId}")
    public LoanStaffApplicationDetailsDto getStaffLoanApplication(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return loanService.getStaffLoanApplication(
                loanId,
                jwt.getSubject(),
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    @GetMapping("/me")
    public List<LoanResponseDto> getMyLoans(
            @AuthenticationPrincipal Jwt jwt
    ) {
        return loanService.getMyLoans(jwt.getSubject());
    }

    @PostMapping("/{loanId}/start-review")
    public LoanResponseDto startLoanReview(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return loanService.startLoanReview(
                loanId,
                jwt.getSubject(),
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    @PostMapping("/{loanId}/review")
    public LoanResponseDto reviewLoan(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody LoanReviewRequestDto request,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return loanService.reviewLoan(
                loanId,
                request,
                jwt.getSubject(),
                ipAddress
        );
    }

    @PostMapping("/{loanId}/disburse")
    public LoanResponseDto disburseLoan(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return loanService.disburseLoan(
                loanId,
                jwt.getSubject(),
                ipAddress
        );
    }

    @PostMapping("/repayments")
    public TransactionHistoryResponseDto repayLoan(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody LoanRepaymentRequestDto request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return transactionService.repayLoan(
                jwt.getSubject(),
                request,
                idempotencyKey,
                ipAddress
        );
    }

    @GetMapping("/{loanId}/repayments")
    public List<LoanRepaymentResponseDto> getLoanRepayments(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return loanService.getLoanRepayments(
                jwt.getSubject(),
                loanId
        );
    }

    @GetMapping("/{loanId}/late-payment-charges")
    public List<org.bank.bms.loan.dto.LatePaymentChargeResponseDto> getLatePaymentCharges(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return loanService.getLatePaymentCharges(jwt.getSubject(), loanId);
    }

    @GetMapping("/{loanId}/schedule")
    public List<LoanRepaymentScheduleResponseDto> getLoanRepaymentSchedule(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return loanService.getLoanRepaymentSchedule(
                jwt.getSubject(),
                loanId
        );
    }

}