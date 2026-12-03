package org.bank.bms.user.controller;

import org.bank.bms.exception.GlobalExceptionHandler;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.CustomerProfileRequestDto;
import org.bank.bms.user.dto.CustomerProfileResponseDto;
import org.bank.bms.user.service.CustomerService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({GlobalExceptionHandler.class, UserTestSecurityConfig.class})
class CustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerService customerService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void updateMyProfile_returnsUpdatedProfile_whenValidRequest() throws Exception {
        UUID customerId = UUID.randomUUID();
        String subject = "customer-123";

        CustomerProfileResponseDto response = new CustomerProfileResponseDto(
                customerId,
                "John",
                "Doe",
                "9876543210",
                LocalDate.of(1995, 5, 15),
                "123 Main St",
                "Hyderabad",
                "500001"
        );

        when(customerService.updateMyProfile(eq(subject), any(CustomerProfileRequestDto.class)))
                .thenReturn(response);

        mockMvc.perform(put("/api/v1/customers/me")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")).jwt(jwt -> jwt.subject(subject)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "phone": "9876543210",
                                    "dateOfBirth": "1995-05-15",
                                    "addressLine": "123 Main St",
                                    "city": "Hyderabad",
                                    "postalCode": "500001"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.firstName").value("John"))
                .andExpect(jsonPath("$.lastName").value("Doe"))
                .andExpect(jsonPath("$.phone").value("9876543210"))
                .andExpect(jsonPath("$.city").value("Hyderabad"));

        verify(customerService).updateMyProfile(eq(subject), any(CustomerProfileRequestDto.class));
    }

    @Test
    void updateMyProfile_returnsBadRequest_whenPhoneIsInvalid() throws Exception {
        mockMvc.perform(put("/api/v1/customers/me")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")).jwt(jwt -> jwt.subject("customer-123")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "phone": "12345",
                                    "dateOfBirth": "1995-05-15",
                                    "addressLine": "123 Main St",
                                    "city": "Hyderabad",
                                    "postalCode": "500001"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(customerService);
    }

    @Test
    void updateMyProfile_returnsNotFound_whenCustomerDoesNotExist() throws Exception {
        String subject = "unknown-subject";

        when(customerService.updateMyProfile(eq(subject), any(CustomerProfileRequestDto.class)))
                .thenThrow(new ResourceNotFoundException("Customer profile not found"));

        mockMvc.perform(put("/api/v1/customers/me")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")).jwt(jwt -> jwt.subject(subject)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "phone": "9876543210",
                                    "dateOfBirth": "1995-05-15",
                                    "addressLine": "123 Main St",
                                    "city": "Hyderabad",
                                    "postalCode": "500001"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Customer profile not found"));
    }

    @Test
    void updateMyProfile_returnsUnauthorized_whenUnauthenticated() throws Exception {
        mockMvc.perform(put("/api/v1/customers/me")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "phone": "9876543210",
                                    "dateOfBirth": "1995-05-15",
                                    "addressLine": "123 Main St",
                                    "city": "Hyderabad",
                                    "postalCode": "500001"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(customerService);
    }

    @Test
    void getMyProfile_returnsExistingProfile_whenCustomerIsAuthenticated() throws Exception {
        UUID customerId = UUID.randomUUID();
        String subject = "customer-123";

        CustomerProfileResponseDto response = new CustomerProfileResponseDto(
                customerId,
                "John",
                "Doe",
                "9876543210",
                LocalDate.of(1995, 5, 15),
                "123 Main St",
                "Hyderabad",
                "500001"
        );

        when(customerService.getMyProfile(subject)).thenReturn(response);

        mockMvc.perform(get("/api/v1/customers/me")
                        .with(jwt()
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                                .jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.firstName").value("John"))
                .andExpect(jsonPath("$.lastName").value("Doe"))
                .andExpect(jsonPath("$.phone").value("9876543210"))
                .andExpect(jsonPath("$.dateOfBirth").value("1995-05-15"))
                .andExpect(jsonPath("$.addressLine").value("123 Main St"))
                .andExpect(jsonPath("$.city").value("Hyderabad"))
                .andExpect(jsonPath("$.postalCode").value("500001"));

        verify(customerService).getMyProfile(subject);
    }

}