package org.bank.bms.user.dto;

import java.time.LocalDate;
import java.util.UUID;

public record CustomerProfileResponseDto(
        UUID customerId,
        String firstName,
        String lastName,
        String phone,
        LocalDate dateOfBirth,
        String addressLine,
        String city,
        String postalCode
) {}