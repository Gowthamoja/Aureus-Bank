package org.bank.bms.employee.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.employee.dto.*;
import org.bank.bms.employee.entity.EmployeeStatus;
import org.bank.bms.employee.service.EmployeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EmployeeControllerTest {
    EmployeeService employeeService;
    EmployeeController controller;
    UUID employeeId;
    Jwt jwt;
    HttpServletRequest request;

    @BeforeEach void setUp() {
        employeeService = mock(EmployeeService.class);
        controller = new EmployeeController(employeeService);
        employeeId = UUID.randomUUID();
        jwt = Jwt.withTokenValue("token").header("alg", "none")
                .subject("admin-subject").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
    }

    @Test void createEmployee_shouldDelegateAdminSubjectAndIp() {
        CreateEmployeeRequestDto body = new CreateEmployeeRequestDto("staff@example.com", "StrongPass123", "Asha", "Rao", "EMP-001", "BANK_STAFF");
        EmployeeResponseDto expected = response();
        when(employeeService.createEmployee(body, "admin-subject", "127.0.0.1")).thenReturn(expected);
        assertSame(expected, controller.createEmployee(jwt, body, request));
    }

    @Test void getAllEmployees_shouldDelegateSearchAndPageable() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<EmployeeResponseDto> expected = new PageImpl<>(List.of(response()), pageable, 1);
        when(employeeService.getAllEmployees("Asha", pageable)).thenReturn(expected);
        assertSame(expected, controller.getAllEmployees("Asha", pageable));
    }

    @Test void getAllEmployees_shouldRejectPageSizeAboveOneHundred() {
        assertThrows(IllegalArgumentException.class,
                () -> controller.getAllEmployees(null, PageRequest.of(0, 101)));
        verifyNoInteractions(employeeService);
    }

    @Test void getEmployeeById_shouldDelegateId() {
        when(employeeService.getEmployeeById(employeeId)).thenReturn(response());
        assertNotNull(controller.getEmployeeById(employeeId));
    }

    @Test void updateEmployeeStatus_shouldDelegateIdentityAndIp() {
        UpdateEmployeeStatusRequestDto body = new UpdateEmployeeStatusRequestDto(EmployeeStatus.INACTIVE);
        when(employeeService.updateEmployeeStatus(employeeId, body, "admin-subject", "127.0.0.1"))
                .thenReturn(response());
        assertNotNull(controller.updateEmployeeStatus(employeeId, jwt, body, request));
    }

    private EmployeeResponseDto response() {
        return new EmployeeResponseDto(employeeId, UUID.randomUUID(), "Asha", "Rao",
                "staff@example.com", "EMP-001", "BANK_STAFF", "ACTIVE");
    }
}
