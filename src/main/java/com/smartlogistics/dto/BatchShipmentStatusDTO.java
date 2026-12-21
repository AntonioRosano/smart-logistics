package com.smartlogistics.dto;

import com.smartlogistics.model.Priority;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.Zone;

public record BatchShipmentStatusDTO(
        String trackingCode,
        ShipmentStatus status,
        Zone destinationZone,
        Priority priority,
        Long courierId,
        int retryCount,
        int estimatedDeliveryHours
) {
}
