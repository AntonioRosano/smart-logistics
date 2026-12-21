package com.smartlogistics.dto;

import com.smartlogistics.model.ShipmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequestDTO(
        @NotNull ShipmentStatus status
) {
}
