package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AmlCaseNoteRequestDto(

        @NotBlank(message = "Investigation note cannot be empty")
        @Size(
                max = 4000,
                message = "Investigation note cannot exceed 4000 characters"
        )
        String note

) {
}
