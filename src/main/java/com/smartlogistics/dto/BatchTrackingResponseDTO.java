package com.smartlogistics.dto;

import java.util.List;

public record BatchTrackingResponseDTO(
        List<BatchTrackingItemResponseDTO> responses
) {
}
