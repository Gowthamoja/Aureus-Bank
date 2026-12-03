
package org.bank.bms.user.controller;

import org.bank.bms.exception.GlobalExceptionHandler;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.user.service.TransactionPinService;
import org.bank.bms.user.dto.PinResetAuthorizationRequestDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerPinController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({GlobalExceptionHandler.class, UserTestSecurityConfig.class})
class CustomerPinControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CustomerRepository customerRepository;

    @MockitoBean
    private TransactionPinService transactionPinService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void setupTransactionPin_shouldConfigurePin_whenValidCustomer() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String subject = "customer-123";

        User user = new User(subject, "customer@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUserId(userId))
                .thenReturn(Optional.of(customer));

        mockMvc.perform(post("/api/v1/customers/me/pin")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(token -> token.subject(subject)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "pin": "123456"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value("Transaction PIN configured successfully"));

        verify(transactionPinService).setupPin(eq(customer), eq("123456"), anyString());
    }

    @Test
    void setupTransactionPin_shouldReturnForbidden_whenUserIsNotCustomer() throws Exception {
        String subject = "staff-123";

        User staffUser = new User(subject, "staff@example.com");
        staffUser.setId(UUID.randomUUID());
        staffUser.setRole("BANK_STAFF");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(staffUser));

        mockMvc.perform(post("/api/v1/customers/me/pin")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(token -> token.subject(subject)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"pin\": \"123456\" }"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(transactionPinService);
    }

    @Test
    void setupTransactionPin_shouldReturnBadRequest_whenPinIsInvalid() throws Exception {
        mockMvc.perform(post("/api/v1/customers/me/pin")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(token -> token.subject("customer-123")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"pin\": \"12\" }"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                userRepository,
                customerRepository,
                transactionPinService
        );
    }

    @Test
    void setupTransactionPin_shouldReturnUnauthorized_whenUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/v1/customers/me/pin")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"pin\": \"1234\" }"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(
                userRepository,
                customerRepository,
                transactionPinService
        );
    }

    @Test
    void authorizeCustomerPinReset_shouldAuthorize_whenBankStaffIsAuthorized() throws Exception {
        UUID customerId = UUID.randomUUID();
        String staffSubject = "staff-123";

        mockMvc.perform(post("/api/v1/customers/{customerId}/pin/reset", customerId)
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF"))
                                .jwt(token -> token.subject(staffSubject)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"reason\": \"Customer requested reset at branch\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("reset authorized")));

        verify(transactionPinService).authorizePinReset(
                eq(customerId), eq(staffSubject),
                eq("Customer requested reset at branch"), anyString()
        );
    }

    @Test
    void authorizeCustomerPinReset_shouldForbid_whenCustomerAttemptsReset() throws Exception {
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/customers/{customerId}/pin/reset", customerId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"reason\": \"Attempt\" }"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(transactionPinService);
    }

    @Test
    void authorizeCustomerPinReset_shouldRejectBlankReason() throws Exception {
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/customers/{customerId}/pin/reset", customerId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"reason\": \" \" }"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(transactionPinService);
    }

    @Test
    void unlockCustomerPin_shouldUnlockPin_whenBankStaffIsAuthorized() throws Exception {
        UUID customerId = UUID.randomUUID();
        String staffSubject = "staff-123";

        mockMvc.perform(post(
                        "/api/v1/customers/{customerId}/pin/unlock",
                        customerId
                )
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF"))
                                .jwt(token -> token.subject(staffSubject)))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value("Transaction PIN unlocked successfully"));

        verify(transactionPinService).unlockPin(
                eq(customerId),
                eq(staffSubject),
                anyString()
        );
    }

    @Test
    void unlockCustomerPin_shouldReturnForbidden_whenCustomerTriesToUnlock() throws Exception {
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(post(
                        "/api/v1/customers/{customerId}/pin/unlock",
                        customerId
                )
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(transactionPinService);
    }


    @Test
    void getMyPinStatus_shouldReturnConfiguredStatus_whenPinExists() throws Exception {
        UUID userId = UUID.randomUUID();
        String subject = "customer-123";
        OffsetDateTime lockedUntil = OffsetDateTime.now().plusHours(12);

        User user = new User(subject, "customer@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(user);
        customer.setTransactionPinHash("$2a$12$exampleHash");
        customer.setPinFailedAttempts(3);
        customer.setPinLockedUntil(lockedUntil);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUserId(userId))
                .thenReturn(Optional.of(customer));

        mockMvc.perform(MockMvcRequestBuilders.get(
                                "/api/v1/customers/me/pin/status"
                        )
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(token -> token.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.locked").value(true))
                .andExpect(jsonPath("$.lockedUntil").isNotEmpty())
                .andExpect(jsonPath("$.transactionPinHash").doesNotExist());
    }

    @Test
    void getMyPinStatus_shouldReturnNotConfigured_whenPinDoesNotExist() throws Exception {
        UUID userId = UUID.randomUUID();
        String subject = "customer-123";

        User user = new User(subject, "customer@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(user);
        customer.setTransactionPinHash(null);
        customer.setPinFailedAttempts(0);
        customer.setPinLockedUntil(null);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUserId(userId))
                .thenReturn(Optional.of(customer));

        mockMvc.perform(MockMvcRequestBuilders.get(
                                "/api/v1/customers/me/pin/status"
                        )
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(token -> token.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.lockedUntil").doesNotExist());
    }


}
