package com.smartlogistics;

import com.smartlogistics.dto.LoginRequestDTO;
import com.smartlogistics.dto.LoginResponseDTO;
import com.smartlogistics.model.Role;
import com.smartlogistics.security.AuthenticatedUser;
import com.smartlogistics.security.JwtTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthLoginIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JwtTokenService jwtTokenService;

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    @Test
    void loginWithSeededUsersReturnsValidJwt() {
        assertSeedLogin("client1", Role.CLIENT);
        assertSeedLogin("courier1", Role.COURIER);
        assertSeedLogin("admin1", Role.ADMIN);
    }

    private void assertSeedLogin(String username, Role expectedRole) {
        ResponseEntity<LoginResponseDTO> response = client().post()
                .uri("/api/auth/login")
                .body(new LoginRequestDTO(username, "password123"))
                .retrieve()
                .toEntity(LoginResponseDTO.class);

        assertEquals(200, response.getStatusCode().value());
        LoginResponseDTO body = response.getBody();
        assertNotNull(body);
        assertNotNull(body.token());
        assertNotNull(body.userId());
        assertEquals(username, body.username());
        assertEquals(expectedRole, body.role());
        assertTrue(body.expiresInSeconds() > 0);

        AuthenticatedUser decoded = jwtTokenService.verifyToken(body.token());
        assertEquals(body.userId(), decoded.userId());
        assertEquals(username, decoded.username());
        assertEquals(expectedRole, decoded.role());
    }

    @Test
    void loginWithWrongPasswordReturns401() {
        HttpClientErrorException ex = assertThrows(HttpClientErrorException.class, () ->
                client().post()
                        .uri("/api/auth/login")
                        .body(new LoginRequestDTO("client1", "wrong-password"))
                        .retrieve()
                        .toEntity(String.class)
        );
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void loginWithUnknownUserReturns401() {
        HttpClientErrorException ex = assertThrows(HttpClientErrorException.class, () ->
                client().post()
                        .uri("/api/auth/login")
                        .body(new LoginRequestDTO("nonexistent_user", "password123"))
                        .retrieve()
                        .toEntity(String.class)
        );
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void loginWithBlankFieldsReturns400() {
        HttpClientErrorException ex = assertThrows(HttpClientErrorException.class, () ->
                client().post()
                        .uri("/api/auth/login")
                        .body(new LoginRequestDTO("", ""))
                        .retrieve()
                        .toEntity(String.class)
        );
        assertEquals(400, ex.getStatusCode().value());
    }
}
