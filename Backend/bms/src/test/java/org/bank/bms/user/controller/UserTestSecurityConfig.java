package org.bank.bms.user.controller;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@TestConfiguration
@EnableWebSecurity
public class UserTestSecurityConfig implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new AuthenticationPrincipalArgumentResolver());
    }

    @Bean
    SecurityFilterChain userTestSecurityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
        return http
                .csrf(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/customers/me").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/customers/me/pin").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/customers/me/pin/status").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/customers/*/pin/unlock")
                        .hasAnyRole("BANK_STAFF", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/customers/*/pin/reset")
                        .hasAnyRole("BANK_STAFF", "ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .build();
    }
}
