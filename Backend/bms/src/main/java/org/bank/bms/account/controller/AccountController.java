
package org.bank.bms.account.controller;

import org.bank.bms.account.dto.AccountStatusUpdateRequestDto;
import org.bank.bms.account.dto.AccountStaffSummaryDto;
import org.bank.bms.account.dto.AccountResponseDto;
import org.bank.bms.account.dto.AccountReviewRequestDto;
import org.bank.bms.account.dto.CreateAccountRequestDto;
import org.bank.bms.account.service.AccountService;
import org.bank.bms.audit.util.AuditUtils;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    // Create an account
    @PostMapping
    public AccountResponseDto createAccount(
            @Valid @RequestBody CreateAccountRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest) {

        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return accountService.createAccount(
                request,
                jwt.getSubject(),
                ipAddress
        );
    }

    // Get all accounts belonging to the logged-in customer
    @GetMapping("/me")
    public List<AccountResponseDto> getMyAccounts(
            @AuthenticationPrincipal Jwt jwt) {

        UUID customerId = accountService.getCustomerIdForUser(
                jwt.getSubject()
        );

        return accountService.getAccountsByCustomerId(
                customerId,
                jwt.getSubject()
        );
    }

    // Get an account by its ID
    @GetMapping("/{accountId}")
    public AccountResponseDto getAccountById(
            @PathVariable UUID accountId,
            @AuthenticationPrincipal Jwt jwt) {

        return accountService.getAccountById(
                accountId,
                jwt.getSubject()
        );
    }

    // Get an account by its account number
    @GetMapping("/number/{accountNumber}")
    public AccountResponseDto getAccountByNumber(
            @PathVariable String accountNumber,
            @AuthenticationPrincipal Jwt jwt) {

        return accountService.getAccountByNumber(
                accountNumber,
                jwt.getSubject()
        );
    }

    // Bank Staff: pending account application queue.
    @GetMapping("/staff/applications")
    public Page<AccountStaffSummaryDto> getStaffApplications(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(1, Math.min(size, 50)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return accountService.getStaffApplications(jwt.getSubject(), query, pageable,
                AuditUtils.getClientIpAddress(httpRequest));
    }

    // Bank Staff: searchable customer account directory.
    @GetMapping("/staff/accounts")
    public Page<AccountStaffSummaryDto> searchStaffAccounts(
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(1, Math.min(size, 50)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return accountService.searchStaffAccounts(jwt.getSubject(), query, pageable,
                AuditUtils.getClientIpAddress(httpRequest));
    }

    // Bank Staff: account dossier, with access recorded in the audit trail.
    @GetMapping("/staff/accounts/{accountId}")
    public AccountStaffSummaryDto getStaffAccountDetails(
            @PathVariable UUID accountId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return accountService.getStaffAccountDetails(
                accountId, jwt.getSubject(), AuditUtils.getClientIpAddress(httpRequest));
    }

    // Allow bank staff to approve or reject an account application
    @PostMapping("/{accountId}/review")
    public AccountResponseDto reviewAccount(
            @PathVariable UUID accountId,
            @Valid @RequestBody AccountReviewRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest) {

        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return accountService.reviewAccount(
                accountId,
                request,
                jwt.getSubject(),
                ipAddress
        );
    }

    // Allow bank staff to freeze, unfreeze or close an account
    @PostMapping("/{accountId}/status")
    public AccountResponseDto updateAccountStatus(
            @PathVariable UUID accountId,
            @Valid @RequestBody AccountStatusUpdateRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest) {

        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return accountService.updateAccountStatus(
                accountId,
                request,
                jwt.getSubject(),
                ipAddress
        );
    }
}
