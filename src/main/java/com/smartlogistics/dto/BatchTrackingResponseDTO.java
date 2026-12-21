package com.smartlogistics.dto;

import java.util.List;

public record BatchTrackingResponseDTO(
        List<BatchShipmentStatusDTO> shipments,
        List<String> notFoundTrackingCodes
) {
}
