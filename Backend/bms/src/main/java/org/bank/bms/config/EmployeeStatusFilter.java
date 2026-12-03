package org.bank.bms.config;

import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Set;

public class EmployeeStatusFilter extends OncePerRequestFilter {

    private static final Set<String> EMPLOYEE_ROLES = Set.of(
            "ROLE_BANK_STAFF",
            "ROLE_KYC_REVIEWER",
            "ROLE_COMPLIANCE_OFFICER",
            "ROLE_PRINCIPAL_OFFICER"
    );

    private final EmployeeRepository employeeRepository;

    public EmployeeStatusFilter(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        // Continue normally if no authenticated user exists
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {

            filterChain.doFilter(request, response);
            return;
        }

        // Check whether the authenticated user has an employee role
        boolean isEmployee = authentication.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(EMPLOYEE_ROLES::contains);

        // Customer and non-employee accounts are unaffected
        if (!isEmployee) {
            filterChain.doFilter(request, response);
            return;
        }

        // Get the Keycloak subject from the authenticated JWT
        String keycloakSubject = jwtAuthentication.getToken().getSubject();

        if (keycloakSubject == null || keycloakSubject.isBlank()) {
            sendForbiddenResponse(response);
            return;
        }

        // Find the employee using their Keycloak subject
        Employee employee = employeeRepository
                .findByUser_KeycloakSubject(keycloakSubject)
                .orElse(null);

        // Reject requests from missing or inactive employee records
        if (employee == null
                || !"ACTIVE".equalsIgnoreCase(employee.getStatus())) {

            sendForbiddenResponse(response);
            return;
        }

        // Active employees can continue to the requested endpoint
        filterChain.doFilter(request, response);
    }

    private void sendForbiddenResponse(HttpServletResponse response)
            throws IOException {

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        response.getWriter().write(
                "{\"message\":\"Your employee account is inactive or unavailable. Please contact the administrator.\"}"
        );
    }
}
