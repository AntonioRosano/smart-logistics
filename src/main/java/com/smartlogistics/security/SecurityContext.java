package com.smartlogistics.security;

/**
 * Thread-local holder for the currently authenticated caller during an HTTP
 * request.
 * Always cleared in JwtAuthenticationFilter's finally block to prevent
 * thread-pool leaks.
 */

// In Tomcat, each request is handled by a different thread.
// ThreadLocal is used to store the currently authenticated user for the
// duration of the request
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
