package com.smartlogistics;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class JwtFilterIntegrationTest {

    @LocalServerPort
    private int port;

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    @Test
    void protectedEndpointWithoutAuthorizationHeaderReturns401() {
        HttpClientErrorException ex = assertThrows(HttpClientErrorException.class, () ->
                client().get()
                        .uri("/api/logistics/shipments")
                        .retrieve()
                        .toEntity(String.class)
        );
        assertEquals(401, ex.getStatusCode().value());
        assertTrue(ex.getResponseBodyAsString().contains("error"));
    }

    @Test
    void protectedEndpointWithNonBearerHeaderReturns401() {
        HttpClientErrorException ex = assertThrows(HttpClientErrorException.class, () ->
                client().get()
                        .uri("/api/logistics/users")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")
                        .retrieve()
                        .toEntity(String.class)
        );
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void protectedEndpointWithMalformedJwtReturns401() {
        HttpClientErrorException ex = assertThrows(HttpClientErrorException.class, () ->
                client().get()
                        .uri("/api/logistics/shipments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.valid.jwt")
                        .retrieve()
                        .toEntity(String.class)
        );
        assertEquals(401, ex.getStatusCode().value());
    }

    @Test
    void publicEndpointsRemainAccessibleWithoutToken() {
        ResponseEntity<String> health = client().get()
                .uri("/api/health")
                .retrieve()
                .toEntity(String.class);
        assertEquals(200, health.getStatusCode().value());

        ResponseEntity<String> root = client().get()
                .uri("/")
                .retrieve()
                .toEntity(String.class);
        assertEquals(200, root.getStatusCode().value());
        assertNotNull(root.getBody());
    }
}
