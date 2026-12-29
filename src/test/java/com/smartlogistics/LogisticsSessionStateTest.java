package com.smartlogistics;

import com.smartlogistics.dto.AssignCourierRequestDTO;
import com.smartlogistics.dto.CreateDraftRequestDTO;
import com.smartlogistics.dto.LoginRequestDTO;
import com.smartlogistics.dto.LoginResponseDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.dto.UpdateStatusRequestDTO;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.User;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.ParcelRepository;
import com.smartlogistics.repository.ShipmentRepository;
import com.smartlogistics.repository.UserRepository;
import com.smartlogistics.service.ShipmentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LogisticsSessionStateTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private ShipmentService shipmentService;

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
    void draftAddRemoveParcelsAndConfirmLifecycle() {
        RestClient client = authenticatedClient("client1");
        Long createdShipmentId = null;

        try {
            // 1. Create empty DRAFT
            CreateDraftRequestDTO draftReq = new CreateDraftRequestDTO(
                    Zone.NORD, Priority.EXPRESS, List.of()
            );
            ResponseEntity<ShipmentResponseDTO> draftRes = client.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(draftReq)
                    .retrieve()
                    .toEntity(ShipmentResponseDTO.class);

            assertEquals(201, draftRes.getStatusCode().value());
            ShipmentResponseDTO draft = draftRes.getBody();
            assertNotNull(draft);
            createdShipmentId = draft.id();
            assertEquals(ShipmentStatus.DRAFT, draft.status());
            assertTrue(draft.trackingCode().startsWith("TRK-"));
            assertTrue(draft.parcels().isEmpty());

            // 2. Confirming an empty draft must fail with 400
            Long emptyId = createdShipmentId;
            HttpClientErrorException emptyConfirmEx = assertThrows(
                    HttpClientErrorException.BadRequest.class,
                    () -> client.post()
                            .uri("/api/logistics/shipments/{id}/confirm", emptyId)
                            .retrieve()
                            .toBodilessEntity()
            );
            assertEquals(400, emptyConfirmEx.getStatusCode().value());

            // 3. Add two parcels
            ShipmentResponseDTO afterFirst = client.post()
                    .uri("/api/logistics/shipments/{id}/parcels", createdShipmentId)
                    .body(new ParcelRequestDTO(2.0, "30x20x10", "Laptop"))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(afterFirst);
            assertEquals(1, afterFirst.parcels().size());

            ShipmentResponseDTO afterSecond = client.post()
                    .uri("/api/logistics/shipments/{id}/parcels", createdShipmentId)
                    .body(new ParcelRequestDTO(0.5, "10x10x5", "Charger"))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(afterSecond);
            assertEquals(2, afterSecond.parcels().size());

            // 4. Remove the second parcel
            Long secondParcelId = afterSecond.parcels().get(1).id();
            ShipmentResponseDTO afterRemove = client.delete()
                    .uri("/api/logistics/shipments/{id}/parcels/{parcelId}", createdShipmentId, secondParcelId)
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(afterRemove);
            assertEquals(1, afterRemove.parcels().size());

            // 5. Confirm shipment (Remote Facade coarse-grained response)
            ShipmentResponseDTO confirmed = client.post()
                    .uri("/api/logistics/shipments/{id}/confirm", createdShipmentId)
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(confirmed);
            assertEquals(ShipmentStatus.CONFIRMED, confirmed.status());
            assertEquals(1, confirmed.parcels().size());

            // 6. Adding a parcel after confirmation must fail with 400
            Long confirmedId = createdShipmentId;
            assertThrows(
                    HttpClientErrorException.BadRequest.class,
                    () -> client.post()
                            .uri("/api/logistics/shipments/{id}/parcels", confirmedId)
                            .body(new ParcelRequestDTO(1.0, "10x10x10", "Late item"))
                            .retrieve()
                            .toBodilessEntity()
            );

            // 7. GET /{id} returns full shipment with parcels
            ShipmentResponseDTO fetched = client.get()
                    .uri("/api/logistics/shipments/{id}", createdShipmentId)
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(fetched);
            assertEquals(ShipmentStatus.CONFIRMED, fetched.status());
            assertEquals(1, fetched.parcels().size());
        } finally {
            if (createdShipmentId != null) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(createdShipmentId));
                shipmentRepository.deleteById(createdShipmentId);
            }
        }
    }

    @Test
    void assignCourierAndUpdateDeliveryStatusLifecycle() {
        RestClient client = authenticatedClient("client1");
        RestClient courier = authenticatedClient("courier1");
        RestClient admin = authenticatedClient("admin1");
        User demoClient = userRepository.findByUsername("client1").orElseThrow();
        User demoCourier = userRepository.findByUsername("courier1").orElseThrow();
        Long createdShipmentId = null;

        try {
            // 1. Create DRAFT with 1 parcel and confirm as client1
            CreateDraftRequestDTO draftReq = new CreateDraftRequestDTO(
                    Zone.CENTRO,
                    Priority.STANDARD,
                    List.of(new ParcelRequestDTO(1.2, "20x15x10", "Documents"))
            );
            ShipmentResponseDTO draft = client.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(draftReq)
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(draft);
            createdShipmentId = draft.id();

            client.post()
                    .uri("/api/logistics/shipments/{id}/confirm", createdShipmentId)
                    .retrieve()
                    .body(ShipmentResponseDTO.class);

            // 2. Assigning a non-courier user must fail with 400
            Long shipmentId = createdShipmentId;
            assertThrows(
                    HttpClientErrorException.BadRequest.class,
                    () -> admin.put()
                            .uri("/api/logistics/shipments/{id}/assign", shipmentId)
                            .body(new AssignCourierRequestDTO(demoClient.getId()))
                            .retrieve()
                            .toBodilessEntity()
            );

            // 3. Assign courier1 as admin1
            ShipmentResponseDTO assigned = admin.put()
                    .uri("/api/logistics/shipments/{id}/assign", createdShipmentId)
                    .body(new AssignCourierRequestDTO(demoCourier.getId()))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(assigned);
            assertEquals(demoCourier.getId(), assigned.courierId());

            // 4. IN_TRANSIT -> FAILED (retryCount = 1) -> IN_TRANSIT -> DELIVERED as courier1
            ShipmentResponseDTO inTransit = courier.put()
                    .uri("/api/logistics/shipments/{id}/status", createdShipmentId)
                    .body(new UpdateStatusRequestDTO(ShipmentStatus.IN_TRANSIT))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(inTransit);
            assertEquals(ShipmentStatus.IN_TRANSIT, inTransit.status());

            ShipmentResponseDTO failed = courier.put()
                    .uri("/api/logistics/shipments/{id}/status", createdShipmentId)
                    .body(new UpdateStatusRequestDTO(ShipmentStatus.FAILED))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(failed);
            assertEquals(ShipmentStatus.FAILED, failed.status());
            assertEquals(1, failed.retryCount());

            courier.put()
                    .uri("/api/logistics/shipments/{id}/status", createdShipmentId)
                    .body(new UpdateStatusRequestDTO(ShipmentStatus.IN_TRANSIT))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);

            ShipmentResponseDTO delivered = courier.put()
                    .uri("/api/logistics/shipments/{id}/status", createdShipmentId)
                    .body(new UpdateStatusRequestDTO(ShipmentStatus.DELIVERED))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(delivered);
            assertEquals(ShipmentStatus.DELIVERED, delivered.status());
            assertNotNull(delivered.deliveredAt());

            // 5. Illegal status transition from DELIVERED returns 400
            assertThrows(
                    HttpClientErrorException.BadRequest.class,
                    () -> courier.put()
                            .uri("/api/logistics/shipments/{id}/status", shipmentId)
                            .body(new UpdateStatusRequestDTO(ShipmentStatus.IN_TRANSIT))
                            .retrieve()
                            .toBodilessEntity()
            );

            // 6. Missing shipment returns 404
            assertThrows(
                    HttpClientErrorException.NotFound.class,
                    () -> admin.get()
                            .uri("/api/logistics/shipments/{id}", 999999L)
                            .retrieve()
                            .toBodilessEntity()
            );
        } finally {
            if (createdShipmentId != null) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(createdShipmentId));
                shipmentRepository.deleteById(createdShipmentId);
            }
        }
    }

    @Test
    void cancelDraftAndCleanupExpiredDraftSessions() {
        RestClient client = authenticatedClient("client1");
        User demoClient = userRepository.findByUsername("client1").orElseThrow();
        Long activeDraftId = null;
        Long expiredDraftId = null;

        try {
            // 1. Create a DRAFT with 1 parcel and cancel it via DELETE /{id}
            ShipmentResponseDTO toCancel = client.post()
                    .uri("/api/logistics/shipments/draft")
                    .body(new CreateDraftRequestDTO(
                            Zone.NORD,
                            Priority.STANDARD,
                            List.of(new ParcelRequestDTO(1.5, "15x15x15", "Cancel me"))
                    ))
                    .retrieve()
                    .body(ShipmentResponseDTO.class);
            assertNotNull(toCancel);

            ResponseEntity<Void> deleteRes = client.delete()
                    .uri("/api/logistics/shipments/{id}", toCancel.id())
                    .retrieve()
                    .toBodilessEntity();
            assertEquals(204, deleteRes.getStatusCode().value());
            assertFalse(shipmentRepository.existsById(toCancel.id()));
            assertTrue(parcelRepository.findByShipmentId(toCancel.id()).isEmpty());

            // 2. Create two drafts: one active, one expired (lastUpdatedAt 2 hours ago)
            Shipment active = shipmentRepository.save(
                    new Shipment("TRK-ACT-" + System.nanoTime(), demoClient.getId(), Zone.SUD, Priority.STANDARD)
            );
            activeDraftId = active.getId();

            Shipment expired = new Shipment("TRK-EXP-" + System.nanoTime(), demoClient.getId(), Zone.CENTRO, Priority.EXPRESS);
            expired.setLastUpdatedAt(LocalDateTime.now().minusHours(2));
            expired = shipmentRepository.save(expired);
            expiredDraftId = expired.getId();
            parcelRepository.save(new Parcel(expired, 2.0, "20x20x20", "Abandoned item"));

            int cleaned = shipmentService.cleanupExpiredDrafts(LocalDateTime.now().minusMinutes(30));
            assertTrue(cleaned >= 1);
            assertFalse(shipmentRepository.existsById(expiredDraftId));
            assertTrue(parcelRepository.findByShipmentId(expiredDraftId).isEmpty());
            assertTrue(shipmentRepository.existsById(activeDraftId));
            expiredDraftId = null;
        } finally {
            if (activeDraftId != null && shipmentRepository.existsById(activeDraftId)) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(activeDraftId));
                shipmentRepository.deleteById(activeDraftId);
            }
            if (expiredDraftId != null && shipmentRepository.existsById(expiredDraftId)) {
                parcelRepository.deleteAll(parcelRepository.findByShipmentId(expiredDraftId));
                shipmentRepository.deleteById(expiredDraftId);
            }
        }
    }
}
