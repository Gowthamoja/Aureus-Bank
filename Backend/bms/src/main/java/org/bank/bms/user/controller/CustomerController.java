
package org.bank.bms.user.controller;

import jakarta.validation.Valid;
import org.bank.bms.user.dto.CustomerProfileRequestDto;
import org.bank.bms.user.dto.CustomerProfileResponseDto;
import org.bank.bms.user.service.CustomerService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/me")
    public ResponseEntity<CustomerProfileResponseDto> getMyProfile(
            @AuthenticationPrincipal Jwt jwt
    ) {
        String keycloakSubject = jwt.getSubject();

        CustomerProfileResponseDto response =
                customerService.getMyProfile(keycloakSubject);

        return ResponseEntity.ok(response);
    }

    @PutMapping("/me")
    public ResponseEntity<CustomerProfileResponseDto> updateMyProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CustomerProfileRequestDto request
    ) {
        String keycloakSubject = jwt.getSubject();

        CustomerProfileResponseDto response =
                customerService.updateMyProfile(keycloakSubject, request);

        return ResponseEntity.ok(response);
    }
}
