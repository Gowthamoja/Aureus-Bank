package org.bank.bms.user.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.CustomerPinResponseDto;
import org.bank.bms.user.dto.PinStatusResponseDto;
import org.bank.bms.user.dto.PinResetAuthorizationRequestDto;
import org.bank.bms.user.dto.SetupPinRequestDto;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.user.service.TransactionPinService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerPinController {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final TransactionPinService transactionPinService;

    public CustomerPinController(
            UserRepository userRepository,
            CustomerRepository customerRepository,
            TransactionPinService transactionPinService
    ) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.transactionPinService = transactionPinService;
    }

    @GetMapping("/me/pin/status")
    public ResponseEntity<PinStatusResponseDto> getMyPinStatus(
            @AuthenticationPrincipal Jwt jwt
    ) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AccessDeniedException("Unauthenticated request");
        }

        User user = userRepository.findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        if (!"CUSTOMER".equals(user.getRole())) {
            throw new AccessDeniedException(
                    "Only customer accounts can view Transaction PIN status"
            );
        }

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        boolean resetRequired = customer.isPinResetRequired();
        boolean configured = customer.getTransactionPinHash() != null
                && !resetRequired;

        OffsetDateTime lockedUntil = customer.getPinLockedUntil();

        boolean locked = lockedUntil != null
                && lockedUntil.isAfter(OffsetDateTime.now());

        return ResponseEntity.ok(
                new PinStatusResponseDto(
                        configured,
                        locked,
                        locked ? lockedUntil : null,
                        resetRequired
                )
        );
    }

    @PostMapping("/me/pin")
    public ResponseEntity<CustomerPinResponseDto> setupTransactionPin(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SetupPinRequestDto request,
            HttpServletRequest httpRequest
    ) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AccessDeniedException("Unauthenticated request");
        }

        User user = userRepository.findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        if (!"CUSTOMER".equals(user.getRole())) {
            throw new AccessDeniedException(
                    "Only customer accounts can configure a Transaction PIN"
            );
        }

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        transactionPinService.setupPin(
                customer,
                request.pin(),
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return ResponseEntity.ok(
                new CustomerPinResponseDto(
                        "Transaction PIN configured successfully"
                )
        );
    }

    @PostMapping("/{customerId}/pin/reset")
    public ResponseEntity<CustomerPinResponseDto> authorizeCustomerPinReset(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID customerId,
            @Valid @RequestBody PinResetAuthorizationRequestDto request,
            HttpServletRequest httpRequest
    ) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AccessDeniedException("Unauthenticated request");
        }

        transactionPinService.authorizePinReset(
                customerId,
                jwt.getSubject(),
                request.reason(),
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return ResponseEntity.ok(
                new CustomerPinResponseDto(
                        "Transaction PIN reset authorized. Customer must set up a new PIN before using PIN-protected services."
                )
        );
    }

    @PostMapping("/{customerId}/pin/unlock")
    public ResponseEntity<CustomerPinResponseDto> unlockCustomerPin(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID customerId,
            HttpServletRequest httpRequest
    ) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AccessDeniedException("Unauthenticated request");
        }

        transactionPinService.unlockPin(
                customerId,
                jwt.getSubject(),
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return ResponseEntity.ok(
                new CustomerPinResponseDto(
                        "Transaction PIN unlocked successfully"
                )
        );
    }
}
