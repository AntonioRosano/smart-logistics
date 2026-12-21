package com.smartlogistics.dto;

import com.smartlogistics.model.Priority;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.Zone;

import java.time.LocalDateTime;
import java.util.List;

public record ShipmentResponseDTO(
        Long id,
        String trackingCode,
        Long clientId,
        Long courierId,
        Zone destinationZone,
        Priority priority,
        ShipmentStatus status,
        int retryCount,
        LocalDateTime createdAt,
        LocalDateTime deliveredAt,
        List<ParcelResponseDTO> parcels
) {
}
