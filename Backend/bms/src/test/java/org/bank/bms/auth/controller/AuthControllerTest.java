package org.bank.bms.auth.controller;

import org.bank.bms.auth.dto.RegistrationRequestDto;
import org.bank.bms.auth.dto.ResendRegistrationOtpRequestDto;
import org.bank.bms.auth.dto.VerifyRegistrationOtpRequestDto;
import org.bank.bms.auth.service.RegistrationService;
import org.bank.bms.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegistrationService registrationService;

    @Test
    void initiateRegistration_returnsOkForValidRequest() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com",
                                  "password": "Password123",
                                  "firstName": "Test",
                                  "lastName": "Customer"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        "Registration OTP sent successfully to test@example.com"
                ));

        verify(registrationService).initiateRegistration(
                new RegistrationRequestDto(
                        "test@example.com",
                        "Password123",
                        "Test",
                        "Customer"
                )
        );
    }

    @Test
    void initiateRegistration_returnsConflictWhenEmailAlreadyExists() throws Exception {
        doThrow(new IllegalStateException(
                "An account with this email already exists"
        )).when(registrationService).initiateRegistration(any(RegistrationRequestDto.class));

        mockMvc.perform(post("/api/v1/auth/register/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com",
                                  "password": "Password123",
                                  "firstName": "Test",
                                  "lastName": "Customer"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(
                        "An account with this email already exists"
                ));
    }

    @Test
    void initiateRegistration_returnsBadRequestForInvalidEmail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "not-an-email",
                                  "password": "Password123",
                                  "firstName": "Test",
                                  "lastName": "Customer"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registrationService);
    }

    @Test
    void initiateRegistration_returnsBadRequestWhenRequiredFieldsAreMissing() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/initiate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registrationService);
    }

    @Test
    void verifyRegistrationOtp_returnsCreatedWhenRequestIsValid() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com",
                                  "otpCode": "123456",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().string("Customer registered successfully"));

        verify(registrationService).verifyRegistrationOtp(
                eq(new VerifyRegistrationOtpRequestDto(
                        "test@example.com",
                        "123456",
                        "Password123"
                )),
                anyString()
        );
    }

    @Test
    void verifyRegistrationOtp_returnsBadRequestWhenPasswordIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com",
                                  "otpCode": "123456"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registrationService);
    }

    @Test
    void verifyRegistrationOtp_returnsBadRequestForInvalidOtpFormat() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com",
                                  "otpCode": "12345",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registrationService);
    }

    @Test
    void resendRegistrationOtp_returnsOkForValidRequest() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "test@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        "A new registration OTP has been sent to test@example.com"
                ));

        verify(registrationService).resendRegistrationOtp(
                new ResendRegistrationOtpRequestDto("test@example.com")
        );
    }

    @Test
    void resendRegistrationOtp_returnsBadRequestForInvalidEmail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "invalid-email"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(registrationService);
    }
}
