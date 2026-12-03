package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StrReportRequestDto(

        @NotBlank(message = "STR report details cannot be empty")
        @Size(
                max = 10000,
                message = "STR report details cannot exceed 10000 characters"
        )
        String reportDetails

) {}
