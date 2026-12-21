package com.smartlogistics.dto;

public record ParcelResponseDTO(
        Long id,
        Double weightKg,
        String dimensions,
        String description
) {
}
