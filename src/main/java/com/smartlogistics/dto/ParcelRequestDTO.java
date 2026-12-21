package com.smartlogistics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ParcelRequestDTO(
        @NotNull @Positive Double weightKg,
        @NotBlank String dimensions,
        String description
) {
}
