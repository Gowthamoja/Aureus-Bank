package org.bank.bms.auth;

import org.bank.bms.auth.dto.RegistrationRequestDto;
import org.bank.bms.auth.entity.PendingRegistration;
import org.bank.bms.auth.repository.PendingRegistrationRepository;
import org.bank.bms.auth.service.KeycloakUserService;
import org.bank.bms.auth.service.RegistrationService;
import org.bank.bms.notification.service.EmailService;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Transactional
class RegistrationIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private PendingRegistrationRepository pendingRegistrationRepository;

    @MockitoBean
    private KeycloakUserService keycloakUserService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    // Prevent integration tests from requiring a real SMTP/JavaMailSender bean.
    @MockitoBean
    private EmailService emailService;

    @Test
    void initiateRegistration_persistsPendingRegistrationForValidRequest() {
        String email = "registration-" + UUID.randomUUID() + "@example.com";
        when(keycloakUserService.userExists(email)).thenReturn(false);

        registrationService.initiateRegistration(
                new RegistrationRequestDto(
                        email, "Password123", "Test", "Customer"
                )
        );

        PendingRegistration pending = pendingRegistrationRepository
                .findByEmail(email)
                .orElseThrow();

        assertEquals(email, pending.getEmail());
        assertEquals("Test", pending.getFirstName());
        assertEquals("Customer", pending.getLastName());
        assertNotEquals("Password123", pending.getPasswordHash());
        assertEquals(0, pending.getAttempts());
    }

    @Test
    void initiateRegistration_rejectsEmailAlreadyRegisteredLocally() {
        String email = "duplicate-" + UUID.randomUUID() + "@example.com";
        userRepository.saveAndFlush(
                new User("existing-keycloak-" + UUID.randomUUID(), email)
        );

        assertThrows(
                IllegalStateException.class,
                () -> registrationService.initiateRegistration(
                        new RegistrationRequestDto(
                                email, "Password123", "Test", "Customer"
                        )
                )
        );

        verifyNoInteractions(keycloakUserService);
        assertTrue(pendingRegistrationRepository.findByEmail(email).isEmpty());
    }
}
