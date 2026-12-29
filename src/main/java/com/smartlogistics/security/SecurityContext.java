package com.smartlogistics.security;

/**
 * Thread-local holder for the currently authenticated caller during an HTTP request.
 * Always cleared in JwtAuthenticationFilter's finally block to prevent thread-pool leaks.
 */
public final class SecurityContext {

    private static final ThreadLocal<AuthenticatedUser> CURRENT_USER = new ThreadLocal<>();

    private SecurityContext() {
    }

    public static void set(AuthenticatedUser user) {
        CURRENT_USER.set(user);
    }

    public static AuthenticatedUser getCurrentUser() {
        return CURRENT_USER.get();
    }

    public static void clear() {
        CURRENT_USER.remove();
    }
}
