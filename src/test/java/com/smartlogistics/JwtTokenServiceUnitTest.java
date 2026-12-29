package com.smartlogistics;

import com.smartlogistics.exception.AuthenticationException;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.User;
import com.smartlogistics.security.AuthenticatedUser;
import com.smartlogistics.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTokenServiceUnitTest {

    private static final String SECRET = "unit-test-secret-key";
    private static final String ISSUER = "smart-logistics";

    private User sampleUser() {
        User user = new User("client1", "$s0$dummy", Role.CLIENT);
        ReflectionTestUtils.setField(user, "id", 42L);
        return user;
    }

    @Test
    void generateAndVerifyTokenRoundTrip() {
        JwtTokenService service = new JwtTokenService(SECRET, ISSUER, 3600_000L);
        String token = service.generateToken(sampleUser());

        assertNotNull(token);
        AuthenticatedUser authenticated = service.verifyToken(token);
        assertEquals(42L, authenticated.userId());
        assertEquals("client1", authenticated.username());
        assertEquals(Role.CLIENT, authenticated.role());
        assertEquals(3600L, service.getExpirationSeconds());
    }

    @Test
    void verifyRejectsTokenSignedWithDifferentSecret() {
        JwtTokenService signer = new JwtTokenService(SECRET, ISSUER, 3600_000L);
        JwtTokenService verifier = new JwtTokenService("another-secret", ISSUER, 3600_000L);

        String token = signer.generateToken(sampleUser());
        assertThrows(AuthenticationException.class, () -> verifier.verifyToken(token));
    }

    @Test
    void verifyRejectsTokenWithWrongIssuer() {
        JwtTokenService signer = new JwtTokenService(SECRET, "other-issuer", 3600_000L);
        JwtTokenService verifier = new JwtTokenService(SECRET, ISSUER, 3600_000L);

        String token = signer.generateToken(sampleUser());
        assertThrows(AuthenticationException.class, () -> verifier.verifyToken(token));
    }

    @Test
    void verifyRejectsExpiredToken() {
        JwtTokenService expiredSigner = new JwtTokenService(SECRET, ISSUER, -1000L);
        JwtTokenService verifier = new JwtTokenService(SECRET, ISSUER, 3600_000L);

        String token = expiredSigner.generateToken(sampleUser());
        assertThrows(AuthenticationException.class, () -> verifier.verifyToken(token));
    }
}
