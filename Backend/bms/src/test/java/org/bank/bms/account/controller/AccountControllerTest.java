package org.bank.bms.account.controller;

import org.bank.bms.account.dto.AccountResponseDto;
import org.bank.bms.account.dto.AccountReviewRequestDto;
import org.bank.bms.account.dto.AccountStatusUpdateRequestDto;
import org.bank.bms.account.dto.CreateAccountRequestDto;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.service.AccountService;
import org.bank.bms.exception.GlobalExceptionHandler;
import org.bank.bms.exception.ResourceNotFoundException;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({GlobalExceptionHandler.class, AccountControllerTest.TestWebMvcConfig.class})
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    // The test JWT post-processor supplies the token directly; the decoder is
    // present only so the resource-server filter chain can be created.
    @MockitoBean
    private JwtDecoder jwtDecoder;

    /**
     * Registers Spring Security's real @AuthenticationPrincipal resolver.
     * Without it, a Jwt controller parameter may be treated as a model
     * attribute by the MVC test slice.
     */
    @TestConfiguration
    @EnableWebSecurity
    static class TestWebMvcConfig implements WebMvcConfigurer {

        @Override
        public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
            resolvers.add(new AuthenticationPrincipalArgumentResolver());
        }

        @Bean
        SecurityFilterChain accountTestSecurityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(HttpMethod.POST, "/api/v1/accounts")
                            .hasRole("CUSTOMER")
                            .requestMatchers(HttpMethod.POST, "/api/v1/accounts/*/review")
                            .hasRole("BANK_STAFF")
                            .requestMatchers(HttpMethod.POST, "/api/v1/accounts/*/status")
                            .hasRole("BANK_STAFF")
                            .anyRequest().authenticated())
                    .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                    .build();
        }
    }

    private AccountResponseDto createAccountResponse(
            UUID accountId,
            UUID customerId,
            String accountNumber,
            BigDecimal balance) {

        return new AccountResponseDto(
                accountId,
                customerId,
                accountNumber,
                AccountType.SAVINGS,
                balance,
                AccountStatus.ACTIVE,
                "INR",
                OffsetDateTime.parse("2026-01-01T10:00:00Z")
        );
    }

    @Test
    void createAccount_shouldReturnAccountResponse() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        AccountResponseDto response = createAccountResponse(
                accountId, customerId, "123456789012", BigDecimal.ZERO);

        when(accountService.createAccount(
                any(CreateAccountRequestDto.class), eq("customer-123"), any()))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/accounts")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                ))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accountType":"SAVINGS"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(accountId.toString()))
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.accountNumber").value("123456789012"))
                .andExpect(jsonPath("$.accountType").value("SAVINGS"))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.createdAt").exists());

        verify(accountService).createAccount(
                any(CreateAccountRequestDto.class), eq("customer-123"), any());
    }

    @Test
    void getMyAccounts_shouldReturnCustomerAccounts() throws Exception {
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        AccountResponseDto response = createAccountResponse(
                accountId, customerId, "123456789012",
                new BigDecimal("2500.00"));

        when(accountService.getCustomerIdForUser("customer-123"))
                .thenReturn(customerId);

        when(accountService.getAccountsByCustomerId(
                customerId, "customer-123"))
                .thenReturn(List.of(response));

        mockMvc.perform(get("/api/v1/accounts/me")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(accountId.toString()))
                .andExpect(jsonPath("$[0].customerId").value(customerId.toString()))
                .andExpect(jsonPath("$[0].accountNumber").value("123456789012"))
                .andExpect(jsonPath("$[0].accountType").value("SAVINGS"))
                .andExpect(jsonPath("$[0].balance").value(2500.00))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].currency").value("INR"));

        verify(accountService).getCustomerIdForUser("customer-123");
        verify(accountService).getAccountsByCustomerId(
                customerId, "customer-123");
    }

    @Test
    void getAccountById_shouldReturnAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        AccountResponseDto response = createAccountResponse(
                accountId, customerId, "123456789012",
                new BigDecimal("5000.00"));

        when(accountService.getAccountById(accountId, "customer-123"))
                .thenReturn(response);

        mockMvc.perform(get("/api/v1/accounts/{accountId}", accountId)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(accountId.toString()))
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.accountNumber").value("123456789012"))
                .andExpect(jsonPath("$.accountType").value("SAVINGS"))
                .andExpect(jsonPath("$.balance").value(5000.00))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.createdAt").exists());

        verify(accountService).getAccountById(
                accountId, "customer-123");
    }

    @Test
    void getAccountByNumber_shouldReturnAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String accountNumber = "123456789012";

        AccountResponseDto response = createAccountResponse(
                accountId, customerId, accountNumber,
                new BigDecimal("7500.00"));

        when(accountService.getAccountByNumber(
                accountNumber, "customer-123"))
                .thenReturn(response);

        mockMvc.perform(get(
                        "/api/v1/accounts/number/{accountNumber}",
                        accountNumber)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(accountId.toString()))
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.accountNumber").value(accountNumber))
                .andExpect(jsonPath("$.accountType").value("SAVINGS"))
                .andExpect(jsonPath("$.balance").value(7500.00))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.createdAt").exists());

        verify(accountService).getAccountByNumber(
                accountNumber, "customer-123");
    }

    @Test
    void reviewAccount_shouldReturnReviewedAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        AccountResponseDto response = createAccountResponse(
                accountId, customerId, "123456789012",
                BigDecimal.ZERO);

        when(accountService.reviewAccount(
                eq(accountId),
                any(AccountReviewRequestDto.class),
                eq("bank-staff-123"),
                any()))
                .thenReturn(response);

        mockMvc.perform(post(
                        "/api/v1/accounts/{accountId}/review", accountId)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF"))
                                .jwt(jwt -> jwt.subject("bank-staff-123")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"APPROVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(accountId.toString()))
                .andExpect(jsonPath("$.accountNumber").value("123456789012"))
                .andExpect(jsonPath("$.accountType").value("SAVINGS"))
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.currency").value("INR"));

        verify(accountService).reviewAccount(
                eq(accountId),
                any(AccountReviewRequestDto.class),
                eq("bank-staff-123"),
                any());
    }

    @Test
    void updateAccountStatus_shouldReturnUpdatedAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        AccountResponseDto response = createAccountResponse(
                accountId, customerId, "123456789012",
                new BigDecimal("5000.00"));

        when(accountService.updateAccountStatus(
                eq(accountId),
                any(AccountStatusUpdateRequestDto.class),
                eq("bank-staff-123"),
                any()))
                .thenReturn(response);

        mockMvc.perform(post(
                        "/api/v1/accounts/{accountId}/status", accountId)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF"))
                                .jwt(jwt -> jwt.subject("bank-staff-123")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action":"FREEZE","reason":"Customer requested account security freeze"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(accountId.toString()))
                .andExpect(jsonPath("$.accountNumber").value("123456789012"))
                .andExpect(jsonPath("$.balance").value(5000.00))
                .andExpect(jsonPath("$.currency").value("INR"));

        verify(accountService).updateAccountStatus(
                eq(accountId),
                any(AccountStatusUpdateRequestDto.class),
                eq("bank-staff-123"),
                any());
    }

    @Test
    void createAccount_shouldReturnNotFound_whenServiceFails()
            throws Exception {

        when(accountService.createAccount(
                any(CreateAccountRequestDto.class), eq("customer-123"), any()))
                .thenThrow(new ResourceNotFoundException("Customer not found"));

        mockMvc.perform(post("/api/v1/accounts")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                ))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accountType":"SAVINGS"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Customer not found"));
    }

    @Test
    void createAccount_shouldReturnBadRequest_whenAccountTypeIsMissing()
            throws Exception {

        mockMvc.perform(post("/api/v1/accounts")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                ))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountService);
    }

    @Test
    void createAccount_shouldRejectUnauthenticatedRequest()
            throws Exception {

        mockMvc.perform(post("/api/v1/accounts")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"accountType":"SAVINGS"}
                            """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accountService);
    }

    @Test
    void reviewAccount_shouldReturnForbidden_whenUserIsNotBankStaff()
            throws Exception {

        UUID accountId = UUID.randomUUID();

        mockMvc.perform(post(
                        "/api/v1/accounts/{accountId}/review", accountId)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                ))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {"decision":"APPROVE"}
                        """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accountService);
    }

    @Test
    void updateAccountStatus_shouldReturnForbidden_whenUserIsNotBankStaff()
            throws Exception {

        UUID accountId = UUID.randomUUID();

        mockMvc.perform(post(
                        "/api/v1/accounts/{accountId}/status", accountId)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject("customer-123")
                                        .claim("realm_access", Map.of(
                                                "roles", List.of("CUSTOMER")
                                        ))
                                ))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {"action":"FREEZE","reason":"Customer requested account security freeze"}
                        """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accountService);
    }
}