package org.bank.bms.user.dto;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserResponseDtoTest {

    @Test
    void shouldCreateResponseWithCorrectValues() {
        UUID id = UUID.randomUUID();
        String email = "user@example.com";
        String status = "ACTIVE";

        UserResponseDto response = new UserResponseDto(id, email, status);

        assertEquals(id, response.id());
        assertEquals(email, response.email());
        assertEquals(status, response.status());
    }
}
