package org.bank.bms.fraud.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.fraud.dto.FraudReviewResponseDto;
import org.bank.bms.fraud.dto.FraudInvestigationDetailsDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.fraud.service.FraudReviewService;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/fraud")
public class FraudReviewController {

    private final FraudReviewService fraudReviewService;

    public FraudReviewController(FraudReviewService fraudReviewService) {
        this.fraudReviewService = fraudReviewService;
    }

    /** Read-only register across REVIEW, HOLD and BLOCK outcomes. */
    @GetMapping("/register")
    @PreAuthorize("hasAnyRole('BANK_STAFF', 'ADMIN')")
    public ResponseEntity<Page<FraudReviewResponseDto>> getFraudRegister(
            @RequestParam(required = false) FraudStatus fraudStatus,
            @RequestParam(required = false) TransactionStatus transactionStatus,
            @RequestParam(required = false) TransactionType transactionType,
            @RequestParam(required = false) Integer minScore,
            @RequestParam(required = false) Integer maxScore,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime toDate,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(fraudReviewService.searchFraudRegister(
                fraudStatus, transactionStatus, transactionType,
                minScore, maxScore, minAmount, maxAmount,
                fromDate, toDate, search, pageable
        ));
    }

    @GetMapping("/review-queue")
    @PreAuthorize("hasAnyRole('BANK_STAFF', 'ADMIN')")
    public ResponseEntity<Page<FraudReviewResponseDto>> getReviewQueue(
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(fraudReviewService.getPendingReviewQueue(pageable));
    }

    @GetMapping("/review-queue/{transactionId}/investigation")
    @PreAuthorize("hasRole('BANK_STAFF')")
    public ResponseEntity<FraudInvestigationDetailsDto> getInvestigationDetails(
            @PathVariable UUID transactionId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(fraudReviewService.getInvestigationDetails(
                transactionId, jwt.getSubject(), httpRequest.getRemoteAddr()
        ));
    }

    @PostMapping("/review-queue/{transactionId}/approve")
    @PreAuthorize("hasRole('BANK_STAFF')")
    public ResponseEntity<FraudReviewResponseDto> approveTransaction(
            @PathVariable UUID transactionId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(fraudReviewService.approveTransaction(
                transactionId, jwt.getSubject(), httpRequest.getRemoteAddr()
        ));
    }

    @PostMapping("/review-queue/{transactionId}/reject")
    @PreAuthorize("hasRole('BANK_STAFF')")
    public ResponseEntity<FraudReviewResponseDto> rejectTransaction(
            @PathVariable UUID transactionId,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        String reason = (body != null && body.containsKey("reason"))
                ? body.get("reason") : "Manual fraud rejection by bank staff";
        return ResponseEntity.ok(fraudReviewService.rejectTransaction(
                transactionId, jwt.getSubject(), reason, httpRequest.getRemoteAddr()
        ));
    }
}
