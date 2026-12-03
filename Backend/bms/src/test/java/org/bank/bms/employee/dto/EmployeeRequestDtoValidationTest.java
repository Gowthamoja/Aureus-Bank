package org.bank.bms.employee.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.bank.bms.employee.entity.EmployeeStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmployeeRequestDtoValidationTest {
    private Validator validator;
    @BeforeEach void setUp() { validator = Validation.buildDefaultValidatorFactory().getValidator(); }

    @Test void createEmployeeRequest_shouldAcceptValidEmployeeDetails() {
        var dto = new CreateEmployeeRequestDto("staff@example.com", "StrongPass123", "Asha", "Rao", "EMP-001", "BANK_STAFF");
        assertTrue(validator.validate(dto).isEmpty());
    }
    @Test void createEmployeeRequest_shouldRejectInvalidEmail() {
        var dto = new CreateEmployeeRequestDto("not-an-email", "StrongPass123", "Asha", "Rao", "EMP-001", "BANK_STAFF");
        assertFalse(validator.validate(dto).isEmpty());
    }
    @Test void createEmployeeRequest_shouldRejectShortPassword() {
        var dto = new CreateEmployeeRequestDto("staff@example.com", "short", "Asha", "Rao", "EMP-001", "BANK_STAFF");
        assertTrue(validator.validate(dto).stream().anyMatch(v -> v.getPropertyPath().toString().equals("password")));
    }
    @Test void createEmployeeRequest_shouldRejectUnsupportedRole() {
        var dto = new CreateEmployeeRequestDto("staff@example.com", "StrongPass123", "Asha", "Rao", "EMP-001", "ADMIN");
        assertTrue(validator.validate(dto).stream().anyMatch(v -> v.getPropertyPath().toString().equals("role")));
    }
    @Test void createEmployeeRequest_shouldAcceptAllSupportedEmployeeRoles() {
        for (String role : new String[]{"BANK_STAFF", "KYC_REVIEWER", "COMPLIANCE_OFFICER", "PRINCIPAL_OFFICER"}) {
            var dto = new CreateEmployeeRequestDto("staff@example.com", "StrongPass123", "Asha", "Rao", "EMP-001", role);
            assertTrue(validator.validate(dto).isEmpty(), "Role should be valid: " + role);
        }
    }
    @Test void createEmployeeRequest_shouldRejectBlankRequiredFields() {
        var dto = new CreateEmployeeRequestDto(" ", " ", " ", " ", " ", " ");
        assertFalse(validator.validate(dto).isEmpty());
    }
    @Test void updateStatusRequest_shouldRejectNullStatus() {
        assertFalse(validator.validate(new UpdateEmployeeStatusRequestDto(null)).isEmpty());
    }
    @Test void updateStatusRequest_shouldAcceptActiveAndInactive() {
        assertTrue(validator.validate(new UpdateEmployeeStatusRequestDto(EmployeeStatus.ACTIVE)).isEmpty());
        assertTrue(validator.validate(new UpdateEmployeeStatusRequestDto(EmployeeStatus.INACTIVE)).isEmpty());
    }
}
