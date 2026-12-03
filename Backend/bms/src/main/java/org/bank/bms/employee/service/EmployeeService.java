
package org.bank.bms.employee.service;

import org.bank.bms.auth.service.KeycloakAdminService;
import org.bank.bms.auth.service.KeycloakUserService;
import org.bank.bms.employee.dto.CreateEmployeeRequestDto;
import org.bank.bms.employee.dto.EmployeeResponseDto;
import org.bank.bms.employee.dto.UpdateEmployeeStatusRequestDto;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.util.UUID;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final KeycloakUserService keycloakUserService;
    private final KeycloakAdminService keycloakAdminService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate employeeStatusTransactionTemplate;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            UserRepository userRepository,
            KeycloakUserService keycloakUserService,
            KeycloakAdminService keycloakAdminService,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager
    ) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.keycloakUserService = keycloakUserService;
        this.keycloakAdminService = keycloakAdminService;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;

        this.employeeStatusTransactionTemplate =
                new TransactionTemplate(transactionManager);

        this.employeeStatusTransactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    @Transactional
    public EmployeeResponseDto createEmployee(
            CreateEmployeeRequestDto request,
            String adminKeycloakSubject,
            String ipAddress
    ) {

        String email = request.email().trim().toLowerCase();
        String employeeNumber = request.employeeNumber().trim();
        String role = request.role().trim();
        String firstName = request.firstName().trim();
        String lastName = request.lastName().trim();

        // Check whether the email already exists locally.
        if (userRepository.findByEmail(email).isPresent()) {
            throw new IllegalStateException(
                    "An account with this email already exists"
            );
        }

        // Check whether the email already exists in Keycloak.
        if (keycloakUserService.userExists(email)) {
            throw new IllegalStateException(
                    "An account with this email already exists"
            );
        }

        // Check whether the employee number already exists.
        if (employeeRepository.existsByEmployeeNumber(employeeNumber)) {
            throw new IllegalStateException(
                    "An employee with this employee number already exists"
            );
        }

        // Create the employee's identity in Keycloak.
        String keycloakSubject = keycloakUserService.createUserWithoutRole(
                email,
                request.password(),
                firstName,
                lastName
        );

        try {

            // Assign the role selected by the admin in Keycloak.
            keycloakAdminService.assignRealmRole(
                    keycloakSubject,
                    role
            );

            // Create the local User record.
            User user = new User(
                    keycloakSubject,
                    email
            );

            user.setRole(role);

            userRepository.saveAndFlush(user);

            // Create the local Employee record, including names.
            Employee employee = new Employee(
                    user,
                    firstName,
                    lastName,
                    employeeNumber
            );

            employeeRepository.saveAndFlush(employee);

            auditLogService.logAction(
                    adminKeycloakSubject,
                    "EMPLOYEE_CREATED",
                    "EMPLOYEE",
                    employee.getId(),
                    "Admin created an employee with role "
                            + user.getRole()
                            + " and employee number "
                            + employee.getEmployeeNumber(),
                    ipAddress
            );

            // Notify the newly created employee.
            eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            user.getId(),
                            "Employee Account Created",
                            "Your employee account has been created successfully. "
                                    + "You can now log in using your registered email.",
                            NotificationType.GENERAL
                    )
            );

            // Return the employee response.
            return new EmployeeResponseDto(
                    employee.getId(),
                    user.getId(),
                    employee.getFirstName(),
                    employee.getLastName(),
                    user.getEmail(),
                    employee.getEmployeeNumber(),
                    user.getRole(),
                    employee.getStatus()
            );

        } catch (RuntimeException exception) {

            // Remove the Keycloak user if local saving fails.
            try {
                keycloakUserService.deleteUser(keycloakSubject);
            } catch (RuntimeException cleanupException) {
                // Preserve the original exception.
            }

            throw exception;
        }
    }

    // Get all employees or search employees, with pagination.
    public Page<EmployeeResponseDto> getAllEmployees(
            String search,
            Pageable pageable
    ) {

        Page<Employee> employees;

        // If search is empty, return all employees.
        if (search == null || search.isBlank()) {

            employees = employeeRepository
                    .findAllByOrderByCreatedAtDesc(pageable);

        } else {

            // Remove unnecessary spaces from the search term.
            String searchTerm = search.trim();

            // Search employee number, email, first name, or last name.
            employees = employeeRepository
                    .findByEmployeeNumberContainingIgnoreCaseOrUser_EmailContainingIgnoreCaseOrFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrderByCreatedAtDesc(
                            searchTerm,
                            searchTerm,
                            searchTerm,
                            searchTerm,
                            pageable
                    );
        }

        // Convert Employee entities into response DTOs.
        return employees.map(employee -> new EmployeeResponseDto(
                employee.getId(),
                employee.getUser().getId(),
                employee.getFirstName(),
                employee.getLastName(),
                employee.getUser().getEmail(),
                employee.getEmployeeNumber(),
                employee.getUser().getRole(),
                employee.getStatus()
        ));
    }

    // Get a specific employee by employee ID.
    public EmployeeResponseDto getEmployeeById(UUID employeeId) {

        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Employee not found with ID: " + employeeId
                        )
                );

        return new EmployeeResponseDto(
                employee.getId(),
                employee.getUser().getId(),
                employee.getFirstName(),
                employee.getLastName(),
                employee.getUser().getEmail(),
                employee.getEmployeeNumber(),
                employee.getUser().getRole(),
                employee.getStatus()
        );
    }

    public Employee getEmployeeByUserId(UUID userId) {

        return employeeRepository.findByUserId(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Employee not found for user ID: " + userId
                        )
                );
    }

    public Employee getEmployeeByNumber(String employeeNumber) {

        return employeeRepository.findByEmployeeNumber(employeeNumber)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Employee not found with employee number: "
                                        + employeeNumber
                        )
                );
    }

    public boolean employeeNumberExists(String employeeNumber) {
        return employeeRepository.existsByEmployeeNumber(employeeNumber);
    }

    // Activate or deactivate an employee.
    public EmployeeResponseDto updateEmployeeStatus(
            UUID employeeId,
            UpdateEmployeeStatusRequestDto request,
            String adminKeycloakSubject,
            String ipAddress
    ) {

        String newStatus = request.status().name();

        // Retrieve the employee's Keycloak subject from the database.
        String keycloakSubject =
                employeeStatusTransactionTemplate.execute(status -> {

                    Employee employee = employeeRepository.findById(employeeId)
                            .orElseThrow(() ->
                                    new ResourceNotFoundException(
                                            "Employee not found with ID: "
                                                    + employeeId
                                    )
                            );

                    return employee.getUser().getKeycloakSubject();
                });

        if (keycloakSubject == null || keycloakSubject.isBlank()) {
            throw new IllegalStateException(
                    "Employee does not have a valid Keycloak identity"
            );
        }

        EmployeeResponseDto response;

        if ("INACTIVE".equals(newStatus)) {

            // First commit INACTIVE status to PostgreSQL.
            // The security filter will block this employee immediately.
            response = updateLocalEmployeeStatus(
                    employeeId,
                    newStatus,
                    adminKeycloakSubject,
                    ipAddress
            );

            // Then disable the employee's Keycloak account.
            // If this fails, the employee remains blocked locally.
            keycloakUserService.disableUser(keycloakSubject);

        } else if ("ACTIVE".equals(newStatus)) {

            // First enable the employee in Keycloak.
            keycloakUserService.enableUser(keycloakSubject);

            // Then commit ACTIVE status to PostgreSQL.
            // If this fails, the employee remains blocked by the local filter.
            response = updateLocalEmployeeStatus(
                    employeeId,
                    newStatus,
                    adminKeycloakSubject,
                    ipAddress
            );

        } else {
            throw new IllegalArgumentException(
                    "Invalid employee status: " + newStatus
            );
        }

        return response;
    }

    // Updates the local employee status in an independent transaction.
    private EmployeeResponseDto updateLocalEmployeeStatus(
            UUID employeeId,
            String newStatus,
            String adminKeycloakSubject,
            String ipAddress
    ) {

        return employeeStatusTransactionTemplate.execute(status -> {

            Employee employee = employeeRepository.findById(employeeId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Employee not found with ID: " + employeeId
                            )
                    );

            boolean statusChanged =
                    !newStatus.equals(employee.getStatus());

            if (statusChanged) {

                // Update the local employee status.
                employee.setStatus(newStatus);

                employeeRepository.saveAndFlush(employee);

                String auditAction = newStatus.equals("INACTIVE")
                        ? "EMPLOYEE_DEACTIVATED"
                        : "EMPLOYEE_ACTIVATED";

                auditLogService.logAction(
                        adminKeycloakSubject,
                        auditAction,
                        "EMPLOYEE",
                        employee.getId(),
                        "Admin changed employee status to " + newStatus,
                        ipAddress
                );

                // Notify the employee about their account status.
                String notificationTitle;
                String notificationMessage;

                if (newStatus.equals("INACTIVE")) {

                    notificationTitle = "Employee Account Deactivated";

                    notificationMessage =
                            "Your employee account has been deactivated. "
                                    + "You can no longer log in to the banking system.";

                } else {

                    notificationTitle = "Employee Account Activated";

                    notificationMessage =
                            "Your employee account has been activated. "
                                    + "You can now log in to the banking system.";
                }

                eventPublisher.publishEvent(
                        new NotificationRequestedEvent(
                                employee.getUser().getId(),
                                notificationTitle,
                                notificationMessage,
                                NotificationType.GENERAL
                        )
                );
            }

            // Return the updated employee details.
            return new EmployeeResponseDto(
                    employee.getId(),
                    employee.getUser().getId(),
                    employee.getFirstName(),
                    employee.getLastName(),
                    employee.getUser().getEmail(),
                    employee.getEmployeeNumber(),
                    employee.getUser().getRole(),
                    employee.getStatus()
            );
        });
    }
}
