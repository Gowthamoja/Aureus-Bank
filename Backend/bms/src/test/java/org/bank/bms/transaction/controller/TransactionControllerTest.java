package org.bank.bms.transaction.controller;

import org.bank.bms.transaction.dto.DepositRequestDto;
import org.bank.bms.transaction.dto.DepositResponseDto;
import org.bank.bms.transaction.dto.TransactionHistoryResponseDto;
import org.bank.bms.transaction.dto.TransferRequestDto;
import org.bank.bms.transaction.dto.TransferResponseDto;
import org.bank.bms.transaction.dto.WithdrawalRequestDto;
import org.bank.bms.transaction.dto.WithdrawalResponseDto;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.service.TransactionService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransactionController.class)
@Import(TransactionControllerTest.TestSecurityConfiguration.class)
class TransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransactionService transactionService;

    /*
     * A WebMvcTest slice does not load the application's production
     * SecurityConfig. This small test-only chain enables the Spring Security
     * filter that loads the SecurityContext created by .with(jwt()).
     *
     * All requests are permitted here because these tests focus on controller
     * behavior and service delegation, not production authorization rules.
     * The production SecurityConfig is not modified or replaced.
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebSecurity
    static class TestSecurityConfiguration {

        @Bean
        SecurityFilterChain testSecurityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .authorizeHttpRequests(authorize -> authorize
                            .anyRequest().permitAll()
                    )
                    .oauth2ResourceServer(oauth2 -> oauth2
                            .jwt(Customizer.withDefaults())
                    )
                    .build();
        }
    }

    /*
     * The test security chain requires a JwtDecoder bean to initialize.
     * The jwt() request post-processor supplies an already-authenticated
     * JwtAuthenticationToken, so this mock is not called by these tests.
     */
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void transferMoney_shouldReturnTransferResponse() throws Exception {
        UUID transactionId = UUID.randomUUID();

        TransferResponseDto response = new TransferResponseDto(
                transactionId,
                "ACC001",
                "ACC002",
                new BigDecimal("100.00"),
                TransactionStatus.COMPLETED,
                OffsetDateTime.parse("2026-01-01T10:00:00Z")
        );

        when(transactionService.transferMoney(
                any(TransferRequestDto.class),
                eq("customer-123"),
                eq("transfer-key-001"),
                any(String.class)
        )).thenReturn(response);

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject("customer-123")))
                        .header("Idempotency-Key", "transfer-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "fromAccountNumber": "ACC001",
                                    "toAccountNumber": "ACC002",
                                    "amount": 100.00,
                                    "transactionPin": "123456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value(transactionId.toString()))
                .andExpect(jsonPath("$.fromAccountNumber").value("ACC001"))
                .andExpect(jsonPath("$.toAccountNumber").value("ACC002"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        verify(transactionService).transferMoney(
                any(TransferRequestDto.class),
                eq("customer-123"),
                eq("transfer-key-001"),
                any(String.class)
        );
    }

    @Test
    void depositMoney_shouldReturnDepositResponse() throws Exception {
        UUID transactionId = UUID.randomUUID();

        DepositResponseDto response = new DepositResponseDto(
                transactionId,
                "ACC001",
                new BigDecimal("500.00"),
                TransactionStatus.COMPLETED,
                OffsetDateTime.parse("2026-01-01T10:00:00Z")
        );

        when(transactionService.depositMoney(
                any(DepositRequestDto.class),
                eq("customer-123"),
                eq("deposit-key-001"),
                any(String.class)
        )).thenReturn(response);

        mockMvc.perform(post("/api/v1/transactions/deposit")
                        .with(jwt().jwt(jwt -> jwt.subject("customer-123")))
                        .header("Idempotency-Key", "deposit-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "accountNumber": "ACC001",
                                    "amount": 500.00
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value(transactionId.toString()))
                .andExpect(jsonPath("$.accountNumber").value("ACC001"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        verify(transactionService).depositMoney(
                any(DepositRequestDto.class),
                eq("customer-123"),
                eq("deposit-key-001"),
                any(String.class)
        );
    }

    @Test
    void withdrawMoney_shouldReturnWithdrawalResponse() throws Exception {
        UUID transactionId = UUID.randomUUID();

        WithdrawalResponseDto response = new WithdrawalResponseDto(
                transactionId,
                "ACC001",
                new BigDecimal("200.00"),
                TransactionStatus.COMPLETED,
                OffsetDateTime.parse("2026-01-01T10:00:00Z")
        );

        when(transactionService.withdrawMoney(
                any(WithdrawalRequestDto.class),
                eq("customer-123"),
                eq("withdraw-key-001"),
                any(String.class)
        )).thenReturn(response);

        mockMvc.perform(post("/api/v1/transactions/withdraw")
                        .with(jwt().jwt(jwt -> jwt.subject("customer-123")))
                        .header("Idempotency-Key", "withdraw-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "accountNumber": "ACC001",
                                    "amount": 200.00,
                                    "transactionPin": "123456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value(transactionId.toString()))
                .andExpect(jsonPath("$.accountNumber").value("ACC001"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        verify(transactionService).withdrawMoney(
                any(WithdrawalRequestDto.class),
                eq("customer-123"),
                eq("withdraw-key-001"),
                any(String.class)
        );
    }

    @Test
    void transferMoney_shouldReturnBadRequest_whenSourceAccountIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject("customer-123")))
                        .header("Idempotency-Key", "transfer-key-002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "toAccountNumber": "ACC002",
                                    "amount": 100.00,
                                    "transactionPin": "123456"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(transactionService);
    }

    @Test
    void getMyTransactionHistory_shouldReturnPageForAuthenticatedCustomer() throws Exception {
        when(transactionService.getMyTransactionHistory(
                eq("customer-123"),
                any(Pageable.class)
        )).thenReturn(Page.empty());

        mockMvc.perform(get("/api/v1/transactions/me")
                        .with(jwt().jwt(jwt -> jwt.subject("customer-123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(0));

        verify(transactionService).getMyTransactionHistory(
                eq("customer-123"),
                any(Pageable.class)
        );
    }

    @Test
    void getAccountTransactionHistory_shouldReturnPageForRequestedAccount() throws Exception {
        when(transactionService.getAccountTransactionHistory(
                eq("ACC001"),
                eq("staff-123"),
                any(Pageable.class),
                anyString()
        )).thenReturn(Page.<TransactionHistoryResponseDto>empty());

        mockMvc.perform(get("/api/v1/transactions/account/ACC001")
                        .with(jwt().jwt(jwt -> jwt.subject("staff-123")))
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(0));

        verify(transactionService).getAccountTransactionHistory(
                eq("ACC001"),
                eq("staff-123"),
                any(Pageable.class),
                anyString()
        );
    }
}
