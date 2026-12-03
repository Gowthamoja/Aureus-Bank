package org.bank.bms.user.dto;

import java.util.UUID;

public record UserMeResponseDto(
        UUID userId,
        UUID customerId,
        String email,
        String firstName,
        String lastName,
        String role,
        String status,
        boolean profileCompleted
) {}