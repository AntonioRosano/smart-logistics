package com.smartlogistics.security;

import com.smartlogistics.exception.AuthenticationException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Stateless JWT authentication filter executed once per HTTP request.
 * Protects /api/logistics/** endpoints while leaving public endpoints
 * (static SPA assets, /api/health, /api/auth/login) accessible without a token.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService) {
        this.jwtTokenService = jwtTokenService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!isProtectedPath(path)) {
            filterChain.doFilter(request, response); // No JWT validation for public paths
            return;
        }

        // When the browser makes a request, it includes the JWT token in the
        // Authorization header as a Bearer token.
        // Example: "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
        // We need to extract the token from the header and verify it.

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response, "Missing or invalid Authorization header");
            return;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        try {
            AuthenticatedUser authenticatedUser = jwtTokenService.verifyToken(token);
            SecurityContext.set(authenticatedUser);
            try {
                filterChain.doFilter(request, response); // the filter pass the request to the next filter in the chain
                                                         // and eventually to the controller
            } finally {
                SecurityContext.clear();
            }
        } catch (AuthenticationException ex) {
            SecurityContext.clear();
            writeUnauthorized(response, ex.getMessage());
        }
    }

    private boolean isProtectedPath(String path) {
        return path != null && (path.equals("/api/logistics") || path.startsWith("/api/logistics/"));
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        String safeMessage = message == null
                ? "Unauthorized"
                : message.replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                        .replace("\r", " ")
                        .replace("\n", " ");
        response.getWriter().write("{\"error\":\"" + safeMessage + "\"}");
    }
}
