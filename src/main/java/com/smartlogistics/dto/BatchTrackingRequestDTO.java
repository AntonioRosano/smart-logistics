package com.smartlogistics.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchTrackingRequestDTO(
        @NotEmpty @Valid List<BatchTrackingItemRequestDTO> requests
) {
}
