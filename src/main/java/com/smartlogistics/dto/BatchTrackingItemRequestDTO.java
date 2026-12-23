package com.smartlogistics.dto;

import jakarta.validation.constraints.NotBlank;

public record BatchTrackingItemRequestDTO(
        @NotBlank String requestId,
        String trackingCode,
        Long courierId
) {
}
