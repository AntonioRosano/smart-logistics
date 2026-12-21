package com.smartlogistics.dto;

import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Zone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CreateDraftRequestDTO(
        @NotNull Long clientId,
        @NotNull Zone destinationZone,
        @NotNull Priority priority,
        @Valid List<ParcelRequestDTO> parcels
) {
}
