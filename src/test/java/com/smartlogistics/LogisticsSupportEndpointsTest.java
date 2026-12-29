package com.smartlogistics;

import com.smartlogistics.dto.CreateDraftRequestDTO;
import com.smartlogistics.dto.LoginRequestDTO;
import com.smartlogistics.dto.LoginResponseDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.dto.UserSummaryDTO;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.ParcelRepository;
import com.smartlogistics.repository.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LogisticsSupportEndpointsTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    private RestClient authenticatedClient(String username) {
        RestClient base = RestClient.create("http://localhost:" + port);
        LoginResponseDTO login = base.post()
                .uri("/api/auth/login")
                .body(new LoginRequestDTO(username, "password123"))
                .retrieve()
                .body(LoginResponseDTO.class);
        assertNotNull(login);
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + login.token())
                .build();
    }

    @Test
    void listUsersReturnsSeededUsersWithoutPasswordHash() {
        RestClient admin = authenticatedClient("admin1");

        ResponseEntity<String> rawResponse = admin.get()
                .uri("/api/logistics/users")
                .retrieve()
                .toEntity(String.class);
        assertEquals(200, rawResponse.getStatusCode().value());
        String rawBody = rawResponse.getBody();
        assertNotNull(rawBody);
        assertFalse(rawBody.contains("passwordHash"));

        List<UserSummaryDTO> users = admin.get()
                .uri("/api/logistics/users")
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        assertNotNull(users);
        assertTrue(users.stream().anyMatch(u -> "client1".equals(u.username()) && u.role() == Role.CLIENT));
        assertTrue(users.stream().anyMatch(u -> "courier1".equals(u.username()) && u.role() == Role.COURIER));
        assertTrue(users.stream().anyMatch(u -> "admin1".equals(u.username()) && u.role() == Role.ADMIN));
    }

    @Test
    void listShipmentsReturnsCreatedShipmentWithParcels() {
        RestClient client = authenticatedClient("client1");
        RestClient admin = authenticatedClient("admin1");
        Long createdId = null;

        try {
            ShipmentResponseDTO created = client.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(new CreateDraftRequestDTO(
                            Zone.NORD,
                            Priority.EXPRESS,
                            List.of(new ParcelRequestDTO(3.5, "40x30x20", "Monitor"))
                    ))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(created);
            createdId = created.id();

            List<ShipmentResponseDTO> shipments = admin.get()
                    .uri("/api/logistics/shipments")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            assertNotNull(shipments);
            Long expectedId = createdId;
            ShipmentResponseDTO found = shipments.stream()
                    .filter(s -> s.id().equals(expectedId))
                    .findFirst()
                    .orElse(null);
            assertNotNull(found);
            assertEquals(created.trackingCode(), found.trackingCode());
            assertEquals(1, found.parcels().size());
            assertEquals("Monitor", found.parcels().get(0).description());
        } finally {
            if (createdId != null) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(createdId));
                shipmentRepository.deleteById(createdId);
            }
        }
    }
}
