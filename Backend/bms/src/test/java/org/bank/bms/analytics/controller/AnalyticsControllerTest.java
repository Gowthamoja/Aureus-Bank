package org.bank.bms.analytics.controller;

import org.bank.bms.analytics.dto.DashboardOverviewDto;
import org.bank.bms.analytics.service.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AnalyticsController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import(AnalyticsControllerTest.AnalyticsTestSecurityConfig.class)
class AnalyticsControllerTest {

    private static final String DASHBOARD_URL = "/api/v1/analytics/dashboard";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private AnalyticsService analyticsService;
    @MockitoBean private JwtDecoder jwtDecoder;

    @TestConfiguration
    @EnableWebSecurity
    @EnableMethodSecurity
    static class AnalyticsTestSecurityConfig {
        @Bean
        SecurityFilterChain analyticsTestSecurityFilterChain(HttpSecurity http) throws Exception {
            return http
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(HttpMethod.GET, DASHBOARD_URL).hasRole("ADMIN")
                            .anyRequest().authenticated())
                    .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                    .build();
        }
    }

    private DashboardOverviewDto sampleDashboard() {
        return DashboardOverviewDto.builder()
                .totalCustomers(120)
                .totalEmployees(15)
                .totalAccounts(180)
                .activeAccounts(160)
                .totalTransactions(900)
                .totalTransactionVolume(new BigDecimal("987654.32"))
                .completedTransactions(800)
                .pendingTransactions(50)
                .failedTransactions(50)
                .monthlyTransactionVolume(new BigDecimal("125000.50"))
                .totalDepositAmount(new BigDecimal("400000.00"))
                .totalWithdrawalAmount(new BigDecimal("150000.00"))
                .totalTransferAmount(new BigDecimal("437654.32"))
                .totalLoans(40)
                .totalDisbursedLoanAmount(new BigDecimal("2000000.00"))
                .totalOutstandingLoanPrincipal(new BigDecimal("1250000.00"))
                .pendingKycSubmissions(7)
                .build();
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor adminJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private org.springframework.test.web.servlet.request.RequestPostProcessor customerJwt() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    @Test
    void getDashboardOverview_shouldReturnAllMetricsForAdmin() throws Exception {
        when(analyticsService.getDashboardOverview()).thenReturn(sampleDashboard());

        mockMvc.perform(get(DASHBOARD_URL).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.totalCustomers").value(120))
                .andExpect(jsonPath("$.totalEmployees").value(15))
                .andExpect(jsonPath("$.totalAccounts").value(180))
                .andExpect(jsonPath("$.activeAccounts").value(160))
                .andExpect(jsonPath("$.totalTransactions").value(900))
                .andExpect(jsonPath("$.totalTransactionVolume").value(987654.32))
                .andExpect(jsonPath("$.completedTransactions").value(800))
                .andExpect(jsonPath("$.pendingTransactions").value(50))
                .andExpect(jsonPath("$.failedTransactions").value(50))
                .andExpect(jsonPath("$.monthlyTransactionVolume").value(125000.50))
                .andExpect(jsonPath("$.totalDepositAmount").value(400000.00))
                .andExpect(jsonPath("$.totalWithdrawalAmount").value(150000.00))
                .andExpect(jsonPath("$.totalTransferAmount").value(437654.32))
                .andExpect(jsonPath("$.totalLoans").value(40))
                .andExpect(jsonPath("$.totalDisbursedLoanAmount").value(2000000.00))
                .andExpect(jsonPath("$.totalOutstandingLoanPrincipal").value(1250000.00))
                .andExpect(jsonPath("$.pendingKycSubmissions").value(7));

        verify(analyticsService, times(1)).getDashboardOverview();
    }

    @Test
    void getDashboardOverview_shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get(DASHBOARD_URL))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void getDashboardOverview_shouldRejectCustomerRole() throws Exception {
        mockMvc.perform(get(DASHBOARD_URL).with(customerJwt()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void getDashboardOverview_shouldRejectBankStaffRole() throws Exception {
        mockMvc.perform(get(DASHBOARD_URL)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void getDashboardOverview_shouldRejectComplianceOfficerRole() throws Exception {
        mockMvc.perform(get(DASHBOARD_URL)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COMPLIANCE_OFFICER"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void getDashboardOverview_shouldRejectPrincipalOfficerRole() throws Exception {
        mockMvc.perform(get(DASHBOARD_URL)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PRINCIPAL_OFFICER"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void getDashboardOverview_shouldReturnZeroValuesWhenServiceReturnsEmptyDashboard() throws Exception {
        when(analyticsService.getDashboardOverview()).thenReturn(
                DashboardOverviewDto.builder()
                        .totalTransactionVolume(BigDecimal.ZERO)
                        .monthlyTransactionVolume(BigDecimal.ZERO)
                        .totalDepositAmount(BigDecimal.ZERO)
                        .totalWithdrawalAmount(BigDecimal.ZERO)
                        .totalTransferAmount(BigDecimal.ZERO)
                        .totalDisbursedLoanAmount(BigDecimal.ZERO)
                        .totalOutstandingLoanPrincipal(BigDecimal.ZERO)
                        .build());

        mockMvc.perform(get(DASHBOARD_URL).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(0))
                .andExpect(jsonPath("$.totalTransactionVolume").value(0))
                .andExpect(jsonPath("$.pendingKycSubmissions").value(0));
    }

    @Test
    void getDashboardOverview_shouldReturnInternalServerErrorWhenServiceFails() throws Exception {
        when(analyticsService.getDashboardOverview())
                .thenThrow(new RuntimeException("Analytics aggregation failed"));

        mockMvc.perform(get(DASHBOARD_URL).with(adminJwt()))
                .andExpect(status().is5xxServerError());
    }

    @Test
    void getDashboardOverview_shouldInvokeServiceOnlyOncePerRequest() throws Exception {
        when(analyticsService.getDashboardOverview()).thenReturn(sampleDashboard());

        mockMvc.perform(get(DASHBOARD_URL).with(adminJwt()))
                .andExpect(status().isOk());

        verify(analyticsService, times(1)).getDashboardOverview();
        verifyNoMoreInteractions(analyticsService);
    }

    @Test
    void unknownAnalyticsEndpoint_shouldNotInvokeDashboardService() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/unknown").with(adminJwt()))
                .andExpect(status().isNotFound());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void dashboardEndpoint_shouldBeAvailableOnlyThroughGet() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post(DASHBOARD_URL).with(adminJwt()).with(csrf()))
                .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(analyticsService);
    }

    @Test
    void getDashboardOverview_shouldNotExposeMetricsToAuthenticatedNonAdmin() throws Exception {
        mockMvc.perform(get(DASHBOARD_URL)
                        .with(jwt().authorities(List.of(
                                new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                                new SimpleGrantedAuthority("ROLE_BANK_STAFF")
                        ))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(analyticsService);
    }
}
