
package org.bank.bms.employee.dto;

import java.util.UUID;

public record EmployeeResponseDto(
        UUID id,
        UUID userId,
        String firstName,
        String lastName,
        String email,
        String employeeNumber,
        String role,
        String status
) {
}
