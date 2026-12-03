package org.bank.bms.loan.controller;

import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.loan.dto.DefaultLoanRequestDto;
import org.bank.bms.loan.dto.LoanDelinquencySummaryDto;
import org.bank.bms.loan.dto.RecoveryActionRequestDto;
import org.bank.bms.loan.dto.RecoveryActionResponseDto;
import org.bank.bms.loan.service.LoanDelinquencyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/loans/staff")
public class LoanDelinquencyController {

    private final LoanDelinquencyService delinquencyService;

    public LoanDelinquencyController(LoanDelinquencyService delinquencyService) {
        this.delinquencyService = delinquencyService;
    }

    @GetMapping("/delinquency")
    public Page<LoanDelinquencySummaryDto> getOverdueLoans(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return delinquencyService.getOverdueLoans(search, page, size);
    }

    @GetMapping("/{loanId}/recovery-actions")
    public List<RecoveryActionResponseDto> getRecoveryActions(
            @PathVariable UUID loanId
    ) {
        return delinquencyService.getRecoveryActions(loanId);
    }

    @PostMapping("/{loanId}/recovery-actions")
    public RecoveryActionResponseDto recordRecoveryAction(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RecoveryActionRequestDto request,
            HttpServletRequest httpRequest
    ) {
        return delinquencyService.recordRecoveryAction(
                loanId,
                request,
                jwt.getSubject(),
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    @PostMapping("/{loanId}/default")
    public LoanDelinquencySummaryDto confirmDefault(
            @PathVariable UUID loanId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DefaultLoanRequestDto request,
            HttpServletRequest httpRequest
    ) {
        return delinquencyService.confirmDefault(
                loanId,
                request,
                jwt.getSubject(),
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }
}
