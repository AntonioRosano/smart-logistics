package com.smartlogistics.security;

import com.smartlogistics.model.Role;

/**
 * Represents the authenticated caller extracted from a verified JWT.
 *
 * Deeply immutable because:
 * 1. Java records guarantee shallow immutability (final class, private final fields, no setters).
 * 2. Every component type (Long, String, Role enum) is itself immutable.
 */
public record AuthenticatedUser(
        Long userId,
        String username,
        Role role
) {
}
