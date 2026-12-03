package org.bank.bms.config;

import org.bank.bms.employee.repository.EmployeeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            EmployeeRepository employeeRepository
    ) throws Exception {

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth

                        // Public endpoints
                        .requestMatchers("/api/test").authenticated()

                        // Allow public access to registration endpoints
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/register/**"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/customers/me"
                        ).hasRole("CUSTOMER")

                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/customers/me"
                        ).hasRole("CUSTOMER")

                        // Only KYC reviewers can review submissions
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/kyc/submissions/*/review"
                        ).hasRole("KYC_REVIEWER")

                        // Only customers can submit KYC
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/kyc/submissions"
                        ).hasRole("CUSTOMER")

                        // Only customers can configure transaction PIN
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/customers/me/pin"
                        ).hasRole("CUSTOMER")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/customers/me/pin/status"
                        ).hasRole("CUSTOMER")

                        // Only customers can request new accounts
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/accounts"
                        ).hasRole("CUSTOMER")

                        // Bank Staff account application queue and customer account directory.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/accounts/staff/applications",
                                "/api/v1/accounts/staff/accounts",
                                "/api/v1/accounts/staff/accounts/*"
                        ).hasRole("BANK_STAFF")

                        // Bank Staff customer support lookup and customer dossier.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/customers/staff/lookup",
                                "/api/v1/customers/staff/*"
                        ).hasRole("BANK_STAFF")

                        // Only bank staff can approve or reject account applications
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/accounts/*/review"
                        ).hasRole("BANK_STAFF")

                        // Only bank staff can freeze or close accounts
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/accounts/*/status"
                        ).hasRole("BANK_STAFF")

                        // Bank staff can view the loan application work queue and open a dossier.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/loans/staff/applications",
                                "/api/v1/loans/staff/applications/*"
                        ).hasRole("BANK_STAFF")

                        // Only bank staff can start a formal loan application review.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/loans/*/start-review"
                        ).hasRole("BANK_STAFF")

                        // Only bank staff can approve or reject loan applications
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/loans/*/review"
                        ).hasRole("BANK_STAFF")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/loans/*/disburse"
                        ).hasRole("BANK_STAFF")

                        // Only ADMIN can create employees
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/employees"
                        ).hasRole("ADMIN")

                        // Only ADMIN can view employees
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/employees",
                                "/api/v1/employees/*"
                        ).hasRole("ADMIN")

                        // Only ADMIN can activate or deactivate employees
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/employees/*/status"
                        ).hasRole("ADMIN")

                        // Customers and bank staff can access deposit endpoint
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/transactions/deposit"
                        ).hasAnyRole("CUSTOMER", "BANK_STAFF")

                        // Customers and bank staff can access withdrawal endpoint
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/transactions/withdraw"
                        ).hasAnyRole("CUSTOMER", "BANK_STAFF")

                        // Only customers can make internal transfers
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/transactions/transfer"
                        ).hasRole("CUSTOMER")

                        // Customers can view their own transaction history
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/transactions/me"
                        ).hasRole("CUSTOMER")

                        // Only bank staff and customers can view account transaction history
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/transactions/account/*"
                        ).hasAnyRole("CUSTOMER", "BANK_STAFF")

                        // Only customers can apply for loans
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/loans"
                        ).hasRole("CUSTOMER")

                        // Only customers can repay loans
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/loans/repayments"
                        ).hasRole("CUSTOMER")

                        // Only ADMIN can view audit logs
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/audit-logs"
                        ).hasRole("ADMIN")

                        // Only ADMIN can view analytics metrics
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/analytics/**"
                        ).hasRole("ADMIN")

                        // Fraud investigation and decisions are restricted to Bank Staff.
                        // Admins retain read-only access to the review queue.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/fraud/review-queue/*/investigation"
                        ).hasRole("BANK_STAFF")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/fraud/review-queue/*/approve",
                                "/api/v1/fraud/review-queue/*/reject"
                        ).hasRole("BANK_STAFF")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/fraud/register",
                                "/api/v1/fraud/review-queue"
                        ).hasAnyRole("BANK_STAFF", "ADMIN")

                        .requestMatchers(
                                "/api/v1/fraud/**"
                        ).hasAnyRole("BANK_STAFF", "ADMIN")


                        // AML investigation case register and case dossier.
                        // Admins have read-only oversight access.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/compliance/cases",
                                "/api/v1/compliance/cases/**"
                        ).hasAnyRole(
                                "COMPLIANCE_OFFICER",
                                "PRINCIPAL_OFFICER",
                                "ADMIN"
                        )

                        // Only Compliance Officers can assign cases and add notes.
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/compliance/cases/**"
                        ).hasRole("COMPLIANCE_OFFICER")


                        // Principal Officer case-level review.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/compliance/principal-officer/cases/**"
                        ).hasAnyRole("PRINCIPAL_OFFICER", "ADMIN")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/compliance/principal-officer/cases/**"
                        ).hasRole("PRINCIPAL_OFFICER")


                        // Compliance Officers and Admins can view AML alerts
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/compliance/alerts/**"
                        ).hasAnyRole("COMPLIANCE_OFFICER", "ADMIN")

                        // Only Compliance Officers can manage AML alerts
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/compliance/alerts/**"
                        ).hasRole("COMPLIANCE_OFFICER")

                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/compliance/alerts/**"
                        ).hasRole("COMPLIANCE_OFFICER")

                        // Principal Officers and Admins can view escalated cases and STR reports
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/compliance/principal-officer/**"
                        ).hasAnyRole("PRINCIPAL_OFFICER", "ADMIN")

                        // Only Principal Officers can make decisions and manage STR reports
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/compliance/principal-officer/**"
                        ).hasRole("PRINCIPAL_OFFICER")

                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/compliance/principal-officer/**"
                        ).hasRole("PRINCIPAL_OFFICER")

                        // Only bank staff and admin can authorize a customer T-PIN reset
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/customers/*/pin/reset"
                        ).hasAnyRole("BANK_STAFF", "ADMIN")

                        // Only bank staff and admin can unlock customer transaction PIN
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/customers/*/pin/unlock"
                        ).hasAnyRole("BANK_STAFF", "ADMIN")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/loans/staff/delinquency",
                                "/api/v1/loans/staff/*/recovery-actions"
                        ).hasRole("BANK_STAFF")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/loans/staff/*/recovery-actions",
                                "/api/v1/loans/staff/*/default"
                        ).hasRole("BANK_STAFF")

                        // All other endpoints require authentication
                        .anyRequest().authenticated()
                )

                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt ->
                                jwt.jwtAuthenticationConverter(
                                        jwtAuthenticationConverter()
                                )
                        )
                )

                // Check employee status after JWT authentication
                .addFilterAfter(
                        new EmployeeStatusFilter(employeeRepository),
                        BearerTokenAuthenticationFilter.class
                );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
        );
        configuration.setAllowedHeaders(
                List.of("Authorization", "Content-Type", "Idempotency-Key")
        );
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }

    @Bean
    public Converter<Jwt, ? extends AbstractAuthenticationToken>
    jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter defaultConverter =
                new JwtGrantedAuthoritiesConverter();

        return jwt -> {

            Collection<GrantedAuthority> authorities =
                    new ArrayList<>(defaultConverter.convert(jwt));

            var realmAccess = jwt.getClaimAsMap("realm_access");

            if (realmAccess != null
                    && realmAccess.get("roles") instanceof Collection<?> roleNames) {

                List<GrantedAuthority> realmAuthorities =
                        roleNames.stream()
                                .filter(String.class::isInstance)
                                .map(String.class::cast)
                                .map("ROLE_"::concat)
                                .map(SimpleGrantedAuthority::new)
                                .collect(Collectors.toList());

                authorities.addAll(realmAuthorities);
            }

            return new JwtAuthenticationToken(jwt, authorities);
        };
    }
}
