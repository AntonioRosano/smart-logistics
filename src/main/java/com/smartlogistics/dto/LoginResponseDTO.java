package com.smartlogistics.dto;

import com.smartlogistics.model.Role;

public record LoginResponseDTO(
        String token,
        Long userId,
        String username,
        Role role,
        long expiresInSeconds
) {
}
