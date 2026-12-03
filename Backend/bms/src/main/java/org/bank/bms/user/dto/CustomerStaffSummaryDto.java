package org.bank.bms.user.dto;

import java.util.UUID;

public record CustomerStaffSummaryDto(
        UUID customerId,
        String firstName,
        String lastName,
        String email,
        String phone,
        String userStatus,
        long accountCount
) {
}
