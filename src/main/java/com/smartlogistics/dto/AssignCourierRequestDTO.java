package com.smartlogistics.dto;

import jakarta.validation.constraints.NotNull;

public record AssignCourierRequestDTO(
        @NotNull Long courierId
) {
}
