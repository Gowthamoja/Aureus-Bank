package org.bank.bms.user.dto;

import java.util.UUID;

public record UserResponseDto(
        UUID id,
        String email,
        String status
) {
}
