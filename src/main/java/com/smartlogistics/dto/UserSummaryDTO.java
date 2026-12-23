package com.smartlogistics.dto;

import com.smartlogistics.model.Role;

public record UserSummaryDTO(
        Long id,
        String username,
        Role role
) {
}
