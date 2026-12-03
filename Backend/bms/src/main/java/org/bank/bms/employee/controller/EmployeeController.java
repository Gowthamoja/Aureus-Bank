
package org.bank.bms.employee.controller;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.employee.dto.CreateEmployeeRequestDto;
import org.bank.bms.employee.dto.EmployeeResponseDto;
import org.bank.bms.employee.dto.UpdateEmployeeStatusRequestDto;
import org.bank.bms.employee.service.EmployeeService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    // Create an employee.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeResponseDto createEmployee(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateEmployeeRequestDto request,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return employeeService.createEmployee(
                request,
                jwt.getSubject(),
                ipAddress
        );
    }

    // Get all employees or search employees with pagination.
    @GetMapping
    public Page<EmployeeResponseDto> getAllEmployees(
            @RequestParam(required = false) String search,
            @PageableDefault(size = 10) Pageable pageable
    ) {
        if (pageable.getPageSize() > 100) {
            throw new IllegalArgumentException(
                    "Page size cannot exceed 100"
            );
        }

        return employeeService.getAllEmployees(search, pageable);
    }

    // Get an employee by ID.
    @GetMapping("/{employeeId}")
    public EmployeeResponseDto getEmployeeById(
            @PathVariable UUID employeeId
    ) {
        return employeeService.getEmployeeById(employeeId);
    }

    // Activate or deactivate an employee.
    @PatchMapping("/{employeeId}/status")
    public EmployeeResponseDto updateEmployeeStatus(
            @PathVariable UUID employeeId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateEmployeeStatusRequestDto request,
            HttpServletRequest httpRequest
    ) {
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        return employeeService.updateEmployeeStatus(
                employeeId,
                request,
                jwt.getSubject(),
                ipAddress
        );
    }
}
