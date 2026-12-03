package org.bank.bms.employee.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.auth.service.KeycloakAdminService;
import org.bank.bms.auth.service.KeycloakUserService;
import org.bank.bms.employee.dto.*;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {
    @Mock EmployeeRepository employeeRepository;
    @Mock UserRepository userRepository;
    @Mock KeycloakUserService keycloakUserService;
    @Mock KeycloakAdminService keycloakAdminService;
    @Mock AuditLogService auditLogService;
    @Mock org.springframework.context.ApplicationEventPublisher eventPublisher;
    @Mock PlatformTransactionManager transactionManager;

    EmployeeService service;
    User user;
    Employee employee;
    UUID employeeId;

    @BeforeEach void setUp() {
        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(mock(TransactionStatus.class));
        service = new EmployeeService(employeeRepository, userRepository,
                keycloakUserService, keycloakAdminService, auditLogService,
                eventPublisher, transactionManager);
        user = new User("kc-123", "staff@example.com");
        user.setId(UUID.randomUUID()); user.setRole("BANK_STAFF");
        employee = new Employee(user, "Asha", "Rao", "EMP-001");
        employeeId = UUID.randomUUID(); employee.setId(employeeId);
    }

    @Test void createEmployee_shouldCreateIdentityLocalRecordsAuditAndNotification() {
        CreateEmployeeRequestDto request = new CreateEmployeeRequestDto(
                " STAFF@EXAMPLE.COM ", "StrongPass123", " Asha ", " Rao ", " EMP-001 ", " BANK_STAFF ");
        when(userRepository.findByEmail("staff@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("staff@example.com")).thenReturn(false);
        when(employeeRepository.existsByEmployeeNumber("EMP-001")).thenReturn(false);
        when(keycloakUserService.createUserWithoutRole("staff@example.com", "StrongPass123", "Asha", "Rao"))
                .thenReturn("kc-123");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(i -> {
            User saved = i.getArgument(0); saved.setId(user.getId()); return saved;
        });
        when(employeeRepository.saveAndFlush(any(Employee.class))).thenAnswer(i -> {
            Employee saved = i.getArgument(0); saved.setId(employeeId); return saved;
        });

        EmployeeResponseDto result = service.createEmployee(request, "admin-subject", "127.0.0.1");

        assertEquals(employeeId, result.id());
        assertEquals("staff@example.com", result.email());
        assertEquals("Asha", result.firstName());
        verify(keycloakAdminService).assignRealmRole("kc-123", "BANK_STAFF");
        verify(userRepository).saveAndFlush(any(User.class));
        verify(employeeRepository).saveAndFlush(any(Employee.class));
        verify(auditLogService).logAction(eq("admin-subject"), eq("EMPLOYEE_CREATED"),
                eq("EMPLOYEE"), eq(employeeId), anyString(), eq("127.0.0.1"));
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test void createEmployee_shouldRejectExistingLocalEmail() {
        when(userRepository.findByEmail("staff@example.com")).thenReturn(Optional.of(user));
        CreateEmployeeRequestDto request = request();
        assertThrows(IllegalStateException.class, () -> service.createEmployee(request, "admin", "ip"));
        verifyNoInteractions(keycloakUserService, keycloakAdminService);
        verify(employeeRepository, never()).saveAndFlush(any());
    }

    @Test void createEmployee_shouldRejectEmailAlreadyInKeycloak() {
        when(userRepository.findByEmail("staff@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("staff@example.com")).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> service.createEmployee(request(), "admin", "ip"));
        verify(employeeRepository, never()).existsByEmployeeNumber(anyString());
    }

    @Test void createEmployee_shouldRejectDuplicateEmployeeNumber() {
        when(userRepository.findByEmail("staff@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("staff@example.com")).thenReturn(false);
        when(employeeRepository.existsByEmployeeNumber("EMP-001")).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> service.createEmployee(request(), "admin", "ip"));
        verify(keycloakUserService, never()).createUserWithoutRole(anyString(), anyString(), anyString(), anyString());
    }

    @Test void createEmployee_shouldDeleteKeycloakIdentityWhenLocalCreationFails() {
        when(userRepository.findByEmail("staff@example.com")).thenReturn(Optional.empty());
        when(keycloakUserService.userExists("staff@example.com")).thenReturn(false);
        when(employeeRepository.existsByEmployeeNumber("EMP-001")).thenReturn(false);
        when(keycloakUserService.createUserWithoutRole(anyString(), anyString(), anyString(), anyString())).thenReturn("kc-new");
        doThrow(new RuntimeException("role assignment failed")).when(keycloakAdminService).assignRealmRole("kc-new", "BANK_STAFF");
        assertThrows(RuntimeException.class, () -> service.createEmployee(request(), "admin", "ip"));
        verify(keycloakUserService).deleteUser("kc-new");
    }

    @Test void getAllEmployees_shouldReturnPagedEmployeesWhenSearchIsBlank() {
        Pageable pageable = PageRequest.of(0, 10);
        when(employeeRepository.findAllByOrderByCreatedAtDesc(pageable))
                .thenReturn(new PageImpl<>(List.of(employee), pageable, 1));
        Page<EmployeeResponseDto> result = service.getAllEmployees("  ", pageable);
        assertEquals(1, result.getTotalElements());
        assertEquals("EMP-001", result.getContent().get(0).employeeNumber());
        verify(employeeRepository).findAllByOrderByCreatedAtDesc(pageable);
    }

    @Test void getAllEmployees_shouldTrimSearchTermAndSearchAcrossFields() {
        Pageable pageable = PageRequest.of(0, 10);
        when(employeeRepository.findByEmployeeNumberContainingIgnoreCaseOrUser_EmailContainingIgnoreCaseOrFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrderByCreatedAtDesc(
                "Asha", "Asha", "Asha", "Asha", pageable))
                .thenReturn(new PageImpl<>(List.of(employee), pageable, 1));
        assertEquals(1, service.getAllEmployees(" Asha ", pageable).getTotalElements());
    }

    @Test void getEmployeeById_shouldReturnEmployee() {
        when(employeeRepository.findById(employeeId)).thenReturn(Optional.of(employee));
        assertEquals("staff@example.com", service.getEmployeeById(employeeId).email());
    }

    @Test void getEmployeeById_shouldThrowWhenMissing() {
        when(employeeRepository.findById(employeeId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getEmployeeById(employeeId));
    }

    @Test void getEmployeeByUserId_shouldReturnEmployee() {
        when(employeeRepository.findByUserId(user.getId())).thenReturn(Optional.of(employee));
        assertSame(employee, service.getEmployeeByUserId(user.getId()));
    }

    @Test void getEmployeeByUserId_shouldThrowWhenMissing() {
        when(employeeRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getEmployeeByUserId(user.getId()));
    }

    @Test void getEmployeeByNumber_shouldReturnEmployee() {
        when(employeeRepository.findByEmployeeNumber("EMP-001")).thenReturn(Optional.of(employee));
        assertSame(employee, service.getEmployeeByNumber("EMP-001"));
    }

    @Test void getEmployeeByNumber_shouldThrowWhenMissing() {
        when(employeeRepository.findByEmployeeNumber("UNKNOWN")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getEmployeeByNumber("UNKNOWN"));
    }

    @Test void employeeNumberExists_shouldDelegateToRepository() {
        when(employeeRepository.existsByEmployeeNumber("EMP-001")).thenReturn(true);
        assertTrue(service.employeeNumberExists("EMP-001"));
    }

    @Test void updateEmployeeStatus_shouldDeactivateLocallyThenDisableKeycloak() {
        employee.setStatus("ACTIVE");
        when(employeeRepository.findById(employeeId)).thenReturn(Optional.of(employee));
        EmployeeResponseDto result = service.updateEmployeeStatus(employeeId,
                new UpdateEmployeeStatusRequestDto(org.bank.bms.employee.entity.EmployeeStatus.INACTIVE),
                "admin-subject", "127.0.0.1");
        assertEquals("INACTIVE", result.status());
        verify(employeeRepository).saveAndFlush(employee);
        verify(keycloakUserService).disableUser("kc-123");
        verify(auditLogService).logAction(eq("admin-subject"), eq("EMPLOYEE_DEACTIVATED"),
                eq("EMPLOYEE"), eq(employeeId), anyString(), eq("127.0.0.1"));
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test void updateEmployeeStatus_shouldEnableKeycloakBeforeActivatingLocally() {
        employee.setStatus("INACTIVE");
        when(employeeRepository.findById(employeeId)).thenReturn(Optional.of(employee));
        EmployeeResponseDto result = service.updateEmployeeStatus(employeeId,
                new UpdateEmployeeStatusRequestDto(org.bank.bms.employee.entity.EmployeeStatus.ACTIVE),
                "admin-subject", "127.0.0.1");
        assertEquals("ACTIVE", result.status());
        verify(keycloakUserService).enableUser("kc-123");
        verify(employeeRepository).saveAndFlush(employee);
    }

    @Test void updateEmployeeStatus_shouldRejectEmployeeWithoutKeycloakIdentity() {
        user.setKeycloakSubject(" ");
        when(employeeRepository.findById(employeeId)).thenReturn(Optional.of(employee));
        assertThrows(IllegalStateException.class, () -> service.updateEmployeeStatus(employeeId,
                new UpdateEmployeeStatusRequestDto(org.bank.bms.employee.entity.EmployeeStatus.INACTIVE),
                "admin-subject", "ip"));
        verify(keycloakUserService, never()).disableUser(anyString());
    }

    private CreateEmployeeRequestDto request() {
        return new CreateEmployeeRequestDto("staff@example.com", "StrongPass123", "Asha", "Rao", "EMP-001", "BANK_STAFF");
    }
}
