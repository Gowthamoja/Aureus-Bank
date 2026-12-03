package org.bank.bms.kyc.controller;

import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.GlobalExceptionHandler;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.kyc.dto.KycReviewRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionResponseDto;
import org.bank.bms.kyc.service.KycSubmissionService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.mock.web.MockMultipartFile;

@WebMvcTest(KycSubmissionController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({
        GlobalExceptionHandler.class,
        KycSubmissionControllerTest.TestWebMvcConfig.class
})
class KycSubmissionControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestWebMvcConfig implements WebMvcConfigurer {

        @Override
        public void addArgumentResolvers(
                List<HandlerMethodArgumentResolver> resolvers) {
            resolvers.add(new AuthenticationPrincipalArgumentResolver());
        }

        @Bean
        SecurityFilterChain kycTestSecurityFilterChain(
                HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth
                            .anyRequest().permitAll())
                    .oauth2ResourceServer(oauth2 ->
                            oauth2.jwt(Customizer.withDefaults()))
                    .build();
        }
    }


    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KycSubmissionService kycSubmissionService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void customerCanViewOwnKycDocument() throws Exception {
        UUID submissionId = UUID.randomUUID();

        byte[] pdfContent = "%PDF-1.4 test document"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);

        ByteArrayResource resource = new ByteArrayResource(pdfContent) {
            @Override
            public String getFilename() {
                return "kyc-document.pdf";
            }
        };

        when(kycSubmissionService.getKycDocument(
                submissionId, "customer-subject"
        )).thenReturn(resource);

        mockMvc.perform(
                        get("/api/v1/kyc/submissions/{id}/document", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString(
                                "inline; filename=\"kyc-document.pdf\""
                        )
                ))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(pdfContent));

        verify(kycSubmissionService).getKycDocument(
                submissionId, "customer-subject"
        );
    }

    @Test
    void returnsNotFoundWhenKycDocumentDoesNotExist() throws Exception {
        UUID submissionId = UUID.randomUUID();

        when(kycSubmissionService.getKycDocument(
                submissionId, "customer-subject"
        )).thenThrow(
                new ResourceNotFoundException("KYC document not found")
        );

        mockMvc.perform(
                        get("/api/v1/kyc/submissions/{id}/document", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message")
                        .value("KYC document not found"));
    }

    @Test
    void customerCannotViewAnotherCustomersKycDocument() throws Exception {
        UUID submissionId = UUID.randomUUID();

        when(kycSubmissionService.getKycDocument(
                submissionId, "customer-2-subject"
        )).thenThrow(
                new AccessDeniedException(
                        "You are not allowed to access this KYC document"
                )
        );

        mockMvc.perform(
                        get("/api/v1/kyc/submissions/{id}/document", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("customer-2-subject")))
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value(
                        "You are not allowed to access this KYC document"
                ));
    }

    @Test
    void shouldGetSubmissionById() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        KycSubmissionResponseDto response = new KycSubmissionResponseDto(
                submissionId,
                customerId,
                "PASSPORT",
                "TEST-123",
                "PENDING",
                OffsetDateTime.parse("2026-01-01T10:00:00Z"),
                OffsetDateTime.parse("2026-01-01T10:00:00Z")
        );

        when(kycSubmissionService.getSubmissionById(
                submissionId, "customer-subject"
        )).thenReturn(response);

        mockMvc.perform(
                        get("/api/v1/kyc/submissions/{id}", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(submissionId.toString()))
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.documentType").value("PASSPORT"))
                .andExpect(jsonPath("$.documentNumber").value("TEST-123"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        verify(kycSubmissionService).getSubmissionById(
                submissionId, "customer-subject"
        );
    }

    @Test
    void shouldReturnNotFoundWhenSubmissionDoesNotExist() throws Exception {
        UUID submissionId = UUID.randomUUID();

        when(kycSubmissionService.getSubmissionById(
                submissionId, "customer-subject"
        )).thenThrow(
                new ResourceNotFoundException("KYC submission not found")
        );

        mockMvc.perform(
                        get("/api/v1/kyc/submissions/{id}", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message")
                        .value("KYC submission not found"));
    }

    @Test
    void shouldReturnForbiddenWhenCustomerAccessesAnotherSubmission()
            throws Exception {
        UUID submissionId = UUID.randomUUID();

        when(kycSubmissionService.getSubmissionById(
                submissionId, "customer-subject"
        )).thenThrow(
                new AccessDeniedException("Access denied")
        );

        mockMvc.perform(
                        get("/api/v1/kyc/submissions/{id}", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void shouldListSubmissionsForCurrentUser() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.parse("2026-01-01T10:00:00Z");

        KycSubmissionResponseDto response = new KycSubmissionResponseDto(
                submissionId,
                customerId,
                "PASSPORT",
                "TEST-123",
                "PENDING",
                now,
                now
        );

        when(kycSubmissionService.getSubmissionsForUser(
                eq("customer-subject"), eq(null)
        )).thenReturn(List.of(response));

        mockMvc.perform(
                        get("/api/v1/kyc/submissions")
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(submissionId.toString()))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$.length()").value(1));

        verify(kycSubmissionService).getSubmissionsForUser(
                "customer-subject", null
        );
    }

    @Test
    void shouldListSubmissionsFilteredByStatus() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.parse("2026-01-01T10:00:00Z");

        KycSubmissionResponseDto response = new KycSubmissionResponseDto(
                submissionId,
                customerId,
                "PASSPORT",
                "TEST-123",
                "PENDING",
                now,
                now
        );

        when(kycSubmissionService.getSubmissionsForUser(
                "customer-subject", "PENDING"
        )).thenReturn(List.of(response));

        mockMvc.perform(
                        get("/api/v1/kyc/submissions")
                                .param("status", "PENDING")
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        verify(kycSubmissionService).getSubmissionsForUser(
                "customer-subject", "PENDING"
        );
    }

    @Test
    void shouldReturnForbiddenWhenListingSubmissionsIsDenied()
            throws Exception {
        when(kycSubmissionService.getSubmissionsForUser(
                eq("customer-subject"), eq(null)
        )).thenThrow(new AccessDeniedException("Access denied"));

        mockMvc.perform(
                        get("/api/v1/kyc/submissions")
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void shouldReviewSubmission() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.parse("2026-01-01T10:00:00Z");

        KycSubmissionResponseDto response = new KycSubmissionResponseDto(
                submissionId,
                customerId,
                "PASSPORT",
                "TEST-123",
                "VERIFIED",
                now,
                now
        );

        when(kycSubmissionService.reviewSubmission(
                eq(submissionId),
                any(KycReviewRequestDto.class),
                eq("reviewer-subject"),
                any()
        )).thenReturn(response);

        mockMvc.perform(
                        post("/api/v1/kyc/submissions/{id}/review", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("reviewer-subject")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "decision": "VERIFIED",
                                          "comments": "Documents verified"
                                        }
                                        """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(submissionId.toString()))
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        verify(kycSubmissionService).reviewSubmission(
                eq(submissionId),
                any(KycReviewRequestDto.class),
                eq("reviewer-subject"),
                any()
        );
    }

    @Test
    void shouldReturnBadRequestForInvalidReviewRequest() throws Exception {
        UUID submissionId = UUID.randomUUID();

        mockMvc.perform(
                        post("/api/v1/kyc/submissions/{id}/review", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("reviewer-subject")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "decision": "INVALID",
                                          "comments": "Test"
                                        }
                                        """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(kycSubmissionService);
    }

    @Test
    void shouldReturnConflictWhenReviewCannotBeCompleted() throws Exception {
        UUID submissionId = UUID.randomUUID();

        when(kycSubmissionService.reviewSubmission(
                eq(submissionId),
                any(KycReviewRequestDto.class),
                eq("reviewer-subject"),
                any()
        )).thenThrow(new IllegalStateException(
                "KYC submission has already been finalized"
        ));

        mockMvc.perform(
                        post("/api/v1/kyc/submissions/{id}/review", submissionId)
                                .with(jwt().jwt(token ->
                                        token.subject("reviewer-subject")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "decision": "REJECTED",
                                          "comments": "Documents rejected"
                                        }
                                        """)
                )
                .andExpect(status().isConflict());
    }

    @Test
    void shouldSubmitKyc() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.parse("2026-01-01T10:00:00Z");

        KycSubmissionResponseDto response = new KycSubmissionResponseDto(
                submissionId,
                customerId,
                "PASSPORT",
                "TEST-123",
                "PENDING",
                now,
                now
        );

        when(kycSubmissionService.submitKyc(
                any(KycSubmissionRequestDto.class),
                any(MockMultipartFile.class),
                eq("customer-subject"),
                any()
        )).thenReturn(response);

        MockMultipartFile document = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                "%PDF-1.4 test document".getBytes(
                        java.nio.charset.StandardCharsets.UTF_8
                )
        );

        mockMvc.perform(
                        multipart("/api/v1/kyc/submissions")
                                .file(document)
                                .param("documentType", "PASSPORT")
                                .param("documentNumber", "TEST-123")
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(submissionId.toString()))
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldReturnBadRequestForInvalidSubmissionRequest() throws Exception {
        MockMultipartFile document = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                "%PDF-1.4 test document".getBytes(
                        java.nio.charset.StandardCharsets.UTF_8
                )
        );

        mockMvc.perform(
                        multipart("/api/v1/kyc/submissions")
                                .file(document)
                                .param("documentType", "INVALID")
                                .param("documentNumber", "TEST-123")
                                .with(jwt().jwt(token ->
                                        token.subject("customer-subject")))
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(kycSubmissionService);
    }
}