
package org.bank.bms.transaction.controller;

import org.bank.bms.transaction.dto.DepositRequestDto;
import org.bank.bms.transaction.dto.DepositResponseDto;
import org.bank.bms.transaction.dto.TransferRequestDto;
import org.bank.bms.transaction.dto.TransferResponseDto;
import org.bank.bms.transaction.dto.WithdrawalRequestDto;
import org.bank.bms.transaction.dto.WithdrawalResponseDto;
import org.bank.bms.transaction.dto.TransactionHistoryResponseDto;
import org.bank.bms.transaction.service.TransactionService;
import org.bank.bms.audit.util.AuditUtils;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    // =========================================================
    // TRANSFER
    // =========================================================

    @PostMapping("/transfer")
    public TransferResponseDto transferMoney(
            @Valid @RequestBody TransferRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return transactionService.transferMoney(
                request,
                jwt.getSubject(),
                idempotencyKey,
                ipAddress
        );
    }

    // =========================================================
    // DEPOSIT
    // =========================================================

    @PostMapping("/deposit")
    public DepositResponseDto depositMoney(
            @Valid @RequestBody DepositRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return transactionService.depositMoney(
                request,
                jwt.getSubject(),
                idempotencyKey,
                ipAddress
        );
    }

    // =========================================================
    // WITHDRAWAL
    // =========================================================

    @PostMapping("/withdraw")
    public WithdrawalResponseDto withdrawMoney(
            @Valid @RequestBody WithdrawalRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return transactionService.withdrawMoney(
                request,
                jwt.getSubject(),
                idempotencyKey,
                ipAddress
        );
    }

    // =========================================================
    // CUSTOMER TRANSACTION HISTORY
    // =========================================================

    @GetMapping("/me")
    public Page<TransactionHistoryResponseDto> getMyTransactionHistory(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        return transactionService.getMyTransactionHistory(
                jwt.getSubject(),
                pageable
        );
    }

    // =========================================================
    // BANK STAFF ACCOUNT TRANSACTION HISTORY
    // =========================================================

    @GetMapping("/account/{accountNumber}")
    public Page<TransactionHistoryResponseDto> getAccountTransactionHistory(
            @PathVariable String accountNumber,
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            HttpServletRequest httpRequest
    ) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        return transactionService.getAccountTransactionHistory(
                accountNumber,
                jwt.getSubject(),
                pageable,
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }
}
