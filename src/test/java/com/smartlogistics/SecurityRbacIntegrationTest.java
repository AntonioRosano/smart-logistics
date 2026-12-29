package com.smartlogistics;

import com.smartlogistics.dto.AssignCourierRequestDTO;
import com.smartlogistics.dto.CreateDraftRequestDTO;
import com.smartlogistics.dto.LoginRequestDTO;
import com.smartlogistics.dto.LoginResponseDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.dto.UpdateStatusRequestDTO;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.User;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.ParcelRepository;
import com.smartlogistics.repository.ShipmentRepository;
import com.smartlogistics.repository.UserRepository;
import com.smartlogistics.security.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityRbacIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private PasswordHasher passwordHasher;

    private RestClient authenticatedClient(String username, String password) {
        RestClient base = RestClient.create("http://localhost:" + port);
        LoginResponseDTO login = base.post()
                .uri("/api/auth/login")
                .body(new LoginRequestDTO(username, password))
                .retrieve()
                .body(LoginResponseDTO.class);
        assertNotNull(login);
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + login.token())
                .build();
    }

    @Test
    void roleRestrictionsReturn403Forbidden() {
        RestClient client = authenticatedClient("client1", "password123");
        RestClient courier = authenticatedClient("courier1", "password123");
        RestClient admin = authenticatedClient("admin1", "password123");
        User demoCourier = userRepository.findByUsername("courier1").orElseThrow();
        Long shipmentId = null;

        try {
            ShipmentResponseDTO draft = client.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(new CreateDraftRequestDTO(
                            Zone.NORD,
                            Priority.STANDARD,
                            List.of(new ParcelRequestDTO(1.0, "10x10x10", "Box"))
                    ))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(draft);
            shipmentId = draft.id();
            Long targetId = shipmentId;

            // CLIENT forbidden on ADMIN/COURIER endpoints
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    client.get().uri("/api/logistics/shipments").retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    client.get().uri("/api/logistics/users").retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    client.put().uri("/api/logistics/shipments/{id}/assign", targetId)
                            .body(new AssignCourierRequestDTO(demoCourier.getId()))
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    client.put().uri("/api/logistics/shipments/{id}/status", targetId)
                            .body(new UpdateStatusRequestDTO(ShipmentStatus.IN_TRANSIT))
                            .retrieve().toBodilessEntity());

            // COURIER forbidden on CLIENT/ADMIN endpoints
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    courier.post().uri("/api/logistics/shipments/draft")
                            .body(new CreateDraftRequestDTO(Zone.SUD, Priority.EXPRESS, List.of()))
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    courier.get().uri("/api/logistics/users").retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    courier.get().uri("/api/logistics/shipments").retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    courier.put().uri("/api/logistics/shipments/{id}/assign", targetId)
                            .body(new AssignCourierRequestDTO(demoCourier.getId()))
                            .retrieve().toBodilessEntity());

            // ADMIN forbidden on CLIENT-only draft creation
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    admin.post().uri("/api/logistics/shipments/draft")
                            .body(new CreateDraftRequestDTO(Zone.CENTRO, Priority.STANDARD, List.of()))
                            .retrieve().toBodilessEntity());
        } finally {
            if (shipmentId != null && shipmentRepository.existsById(shipmentId)) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(shipmentId));
                shipmentRepository.deleteById(shipmentId);
            }
        }
    }

    @Test
    void ownershipEnforcementBlocksOtherClientAndOtherCourier() {
        User otherClient = null;
        User otherCourier = null;
        Long shipmentId = null;

        try {
            otherClient = userRepository.save(
                    new User("client_tmp_" + UUID.randomUUID(), passwordHasher.hash("secret123"), Role.CLIENT)
            );
            otherCourier = userRepository.save(
                    new User("courier_tmp_" + UUID.randomUUID(), passwordHasher.hash("secret123"), Role.COURIER)
            );
            User courier1 = userRepository.findByUsername("courier1").orElseThrow();

            RestClient client1Http = authenticatedClient("client1", "password123");
            RestClient otherClientHttp = authenticatedClient(otherClient.getUsername(), "secret123");
            RestClient otherCourierHttp = authenticatedClient(otherCourier.getUsername(), "secret123");
            RestClient adminHttp = authenticatedClient("admin1", "password123");
            ShipmentResponseDTO draft = client1Http.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(new CreateDraftRequestDTO(
                            Zone.NORD,
                            Priority.EXPRESS,
                            List.of(new ParcelRequestDTO(2.0, "20x20x10", "Books"))
                    ))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(draft);
            shipmentId = draft.id();
            Long targetId = shipmentId;
            Long parcelId = draft.parcels().get(0).id();

            // Another CLIENT cannot read, edit, confirm, or cancel client1's shipment
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherClientHttp.get().uri("/api/logistics/shipments/{id}", targetId)
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherClientHttp.post().uri("/api/logistics/shipments/{id}/parcels", targetId)
                            .body(new ParcelRequestDTO(1.0, "10x10x10", "Sneaky"))
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherClientHttp.delete().uri("/api/logistics/shipments/{id}/parcels/{parcelId}", targetId, parcelId)
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherClientHttp.post().uri("/api/logistics/shipments/{id}/confirm", targetId)
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherClientHttp.delete().uri("/api/logistics/shipments/{id}", targetId)
                            .retrieve().toBodilessEntity());

            // Confirm as client1 and assign to courier1 as admin1
            client1Http.post().uri("/api/logistics/shipments/{id}/confirm", targetId)
                    .retrieve().body(ShipmentResponseDTO.class);
            adminHttp.put().uri("/api/logistics/shipments/{id}/assign", targetId)
                    .body(new AssignCourierRequestDTO(courier1.getId()))
                    .retrieve().body(ShipmentResponseDTO.class);

            // Another COURIER cannot read or update status on courier1's shipment
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherCourierHttp.get().uri("/api/logistics/shipments/{id}", targetId)
                            .retrieve().toBodilessEntity());
            assertThrows(HttpClientErrorException.Forbidden.class, () ->
                    otherCourierHttp.put().uri("/api/logistics/shipments/{id}/status", targetId)
                            .body(new UpdateStatusRequestDTO(ShipmentStatus.IN_TRANSIT))
                            .retrieve().toBodilessEntity());

            // ADMIN bypasses ownership on GET /{id} and PUT /{id}/status
            ShipmentResponseDTO adminFetched = adminHttp.get()
                    .uri("/api/logistics/shipments/{id}", targetId)
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(adminFetched);
            assertEquals(targetId, adminFetched.id());

            ShipmentResponseDTO adminUpdated = adminHttp.put()
                    .uri("/api/logistics/shipments/{id}/status", targetId)
                    .body(new UpdateStatusRequestDTO(ShipmentStatus.IN_TRANSIT))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(adminUpdated);
            assertEquals(ShipmentStatus.IN_TRANSIT, adminUpdated.status());
        } finally {
            if (shipmentId != null && shipmentRepository.existsById(shipmentId)) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(shipmentId));
                shipmentRepository.deleteById(shipmentId);
            }
            if (otherClient != null) {
                userRepository.delete(otherClient);
            }
            if (otherCourier != null) {
                userRepository.delete(otherCourier);
            }
        }
    }

    @Test
    void adminCanCancelClientDraftAndMissingShipmentReturns404() {
        RestClient client = authenticatedClient("client1", "password123");
        RestClient admin = authenticatedClient("admin1", "password123");
        Long shipmentId = null;

        try {
            ShipmentResponseDTO draft = client.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(new CreateDraftRequestDTO(Zone.SUD, Priority.STANDARD, List.of()))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(draft);
            shipmentId = draft.id();

            ResponseEntity<Void> cancelled = admin.delete()
                    .uri("/api/logistics/shipments/{id}", shipmentId)
                    .retrieve()
                    .toBodilessEntity();
            assertEquals(204, cancelled.getStatusCode().value());
            assertFalse(shipmentRepository.existsById(shipmentId));
            shipmentId = null;

            // Non-existent shipment with checkOwnership=true must return 404 (not 403)
            assertThrows(HttpClientErrorException.NotFound.class, () ->
                    client.get().uri("/api/logistics/shipments/{id}", 999999L)
                            .retrieve().toBodilessEntity());
        } finally {
            if (shipmentId != null && shipmentRepository.existsById(shipmentId)) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(shipmentId));
                shipmentRepository.deleteById(shipmentId);
            }
        }
    }
}
