package com.smartlogistics.security;

import com.smartlogistics.exception.AuthenticationException;
import com.smartlogistics.model.User;
import com.smartlogistics.repository.UserRepository;
import org.springframework.stereotype.Service;

/**
 * Authenticator pattern: verifies user credentials against salted SCrypt hashes
 * and delegates stateless JWT token issuance to JwtTokenService.
 */
@Service
public class Authenticator {

    public record AuthResult(String token, User user, long expiresInSeconds) {
    }

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final JwtTokenService jwtTokenService;

    public Authenticator(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.jwtTokenService = jwtTokenService;
    }

    public AuthResult authenticate(String username, String rawPassword) {
        // find the user by username in the database
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AuthenticationException("Invalid username or password"));
        // verify the password using scrypt
        if (!passwordHasher.verify(rawPassword, user.getPasswordHash())) {
            throw new AuthenticationException("Invalid username or password");
        }

        // generate the jwt token for the authenticated user
        String token = jwtTokenService.generateToken(user);
        return new AuthResult(token, user, jwtTokenService.getExpirationSeconds());
    }
}
