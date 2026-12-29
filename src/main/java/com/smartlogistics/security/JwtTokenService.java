package com.smartlogistics.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.smartlogistics.exception.AuthenticationException;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Date;

/**
 * Issues and verifies HMAC256 JWT tokens using com.auth0:java-jwt.
 */
@Service
public class JwtTokenService {

    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final String issuer;
    private final long expirationMs;

    public JwtTokenService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.issuer}") String issuer,
            @Value("${jwt.expiration-ms}") long expirationMs
    ) {
        this.algorithm = Algorithm.HMAC256(secret);
        this.issuer = issuer;
        this.expirationMs = expirationMs;
        this.verifier = JWT.require(this.algorithm)
                .withIssuer(this.issuer)
                .build();
    }

    public String generateToken(User user) {
        long now = System.currentTimeMillis();
        return JWT.create()
                .withIssuer(issuer)
                .withSubject(user.getUsername())
                .withClaim("userId", user.getId())
                .withClaim("role", user.getRole().name())
                .withIssuedAt(new Date(now))
                .withExpiresAt(new Date(now + expirationMs))
                .sign(algorithm);
    }

    public AuthenticatedUser verifyToken(String token) {
        if (token == null || token.isBlank()) {
            throw new AuthenticationException("Missing JWT token");
        }
        try {
            DecodedJWT decoded = verifier.verify(token);
            Long userId = decoded.getClaim("userId").asLong();
            String username = decoded.getSubject();
            String roleClaim = decoded.getClaim("role").asString();
            if (userId == null || username == null || username.isBlank() || roleClaim == null) {
                throw new AuthenticationException("Invalid JWT claims");
            }
            Role role = Role.valueOf(roleClaim);
            return new AuthenticatedUser(userId, username, role);
        } catch (JWTVerificationException | IllegalArgumentException ex) {
            throw new AuthenticationException("Invalid or expired JWT token");
        }
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000L;
    }
}
