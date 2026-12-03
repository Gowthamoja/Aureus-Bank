package org.bank.bms.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.auth.dto.RegistrationRequestDto;
import org.bank.bms.auth.dto.ResendRegistrationOtpRequestDto;
import org.bank.bms.auth.dto.VerifyRegistrationOtpRequestDto;
import org.bank.bms.auth.service.RegistrationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegistrationService registrationService;

    public AuthController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/register/initiate")
    public ResponseEntity<String> initiateRegistration(
            @Valid @RequestBody RegistrationRequestDto request
    ) {
        registrationService.initiateRegistration(request);
        return ResponseEntity
                .status(HttpStatus.OK)
                .body("Registration OTP sent successfully to " + request.email());
    }

    @PostMapping("/register/verify")
    public ResponseEntity<String> verifyRegistrationOtp(
            @Valid @RequestBody VerifyRegistrationOtpRequestDto request,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);
        registrationService.verifyRegistrationOtp(request, ipAddress);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body("Customer registered successfully");
    }

    @PostMapping("/register/resend-otp")
    public ResponseEntity<String> resendRegistrationOtp(
            @Valid @RequestBody ResendRegistrationOtpRequestDto request
    ) {
        registrationService.resendRegistrationOtp(request);
        return ResponseEntity
                .status(HttpStatus.OK)
                .body("A new registration OTP has been sent to " + request.email());
    }
}