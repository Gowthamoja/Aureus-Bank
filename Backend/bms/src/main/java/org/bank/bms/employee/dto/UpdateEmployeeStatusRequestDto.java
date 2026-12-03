package org.bank.bms.employee.dto;

import jakarta.validation.constraints.NotNull;
import org.bank.bms.employee.entity.EmployeeStatus;

public record UpdateEmployeeStatusRequestDto(
        @NotNull(message = "Status is required")
        EmployeeStatus status
) {
}