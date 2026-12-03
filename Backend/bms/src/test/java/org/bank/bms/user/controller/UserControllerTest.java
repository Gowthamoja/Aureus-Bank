package org.bank.bms.user.controller;

import org.bank.bms.exception.GlobalExceptionHandler;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.UserMeResponseDto;
import org.bank.bms.user.service.UserService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({GlobalExceptionHandler.class, UserTestSecurityConfig.class})
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void getMyProfile_returnsUserMeResponse_whenAuthenticated() throws Exception {

        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String subject = "user-123";

        UserMeResponseDto response = new UserMeResponseDto(
                userId,
                customerId,
                "john.doe@example.com",
                "John",
                "Doe",
                "CUSTOMER",
                "ACTIVE",
                false
        );

        when(userService.getMyProfile(subject)).thenReturn(response);

        mockMvc.perform(get("/api/v1/users/me")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.email").value("john.doe@example.com"))
                .andExpect(jsonPath("$.firstName").value("John"))
                .andExpect(jsonPath("$.lastName").value("Doe"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.profileCompleted").value(false));

        verify(userService).getMyProfile(subject);
    }

    @Test
    void getMyProfile_returnsNotFound_whenProfileDoesNotExist() throws Exception {

        String subject = "unknown-user";

        when(userService.getMyProfile(subject))
                .thenThrow(new ResourceNotFoundException(
                        "User profile not found for Keycloak identity"
                ));

        mockMvc.perform(get("/api/v1/users/me")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message")
                        .value("User profile not found for Keycloak identity"));

        verify(userService).getMyProfile(subject);
    }

    @Test
    void getMyProfile_returnsUnauthorized_whenUnauthenticated() throws Exception {

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }
}