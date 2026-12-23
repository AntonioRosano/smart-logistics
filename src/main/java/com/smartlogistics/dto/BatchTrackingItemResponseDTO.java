package com.smartlogistics.dto;

import java.util.List;

public record BatchTrackingItemResponseDTO(
        String requestId,
        boolean found,
        List<BatchShipmentStatusDTO> shipments,
        String error
) {
}
