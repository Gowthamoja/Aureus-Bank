package org.bank.bms.compliance.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.compliance.dto.AmlOutboxSummaryResponseDto;
import org.bank.bms.compliance.service.AmlOutboxAdminService;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AmlOutboxAdminControllerTest {
    @Mock AmlOutboxAdminService service;
    @Mock UserRepository userRepository;
    @Mock HttpServletRequest request;
    private AmlOutboxAdminController controller;

    @BeforeEach void setUp() { controller = new AmlOutboxAdminController(service, userRepository); }

    @Test void getSummary_shouldDelegateToAdminService() {
        var summary = new AmlOutboxSummaryResponseDto(1, 2, 3, 4);
        when(service.getSummary()).thenReturn(summary);
        assertThat(controller.getSummary()).isEqualTo(summary);
    }

    @Test void getFailedEvents_shouldRejectPageSizeAboveOneHundred() {
        assertThatThrownBy(() -> controller.getFailedEvents(PageRequest.of(0, 101)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("100");
        verifyNoInteractions(service);
    }

    @Test void retryFailedEvent_shouldResolveAdminAndForwardClientIp() {
        UUID id = UUID.randomUUID();
        User admin = new User("admin-subject", "admin@example.com");
        when(userRepository.findByKeycloakSubject("admin-subject")).thenReturn(Optional.of(admin));
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("admin-subject").build();
        controller.retryFailedEvent(id, jwt, request);
        verify(service).retryFailedEvent(id, admin, "127.0.0.1");
    }
}
