package com.smartlogistics;

import com.smartlogistics.dto.BatchShipmentStatusDTO;
import com.smartlogistics.dto.BatchTrackingItemRequestDTO;
import com.smartlogistics.dto.BatchTrackingItemResponseDTO;
import com.smartlogistics.dto.BatchTrackingRequestDTO;
import com.smartlogistics.dto.BatchTrackingResponseDTO;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.User;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.ShipmentRepository;
import com.smartlogistics.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LogisticsBatchStatusTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Test
    void batchStatusCorrelatesResponsesByRequestIdAndIsolatesItemErrors() {
        RestClient client = RestClient.create("http://localhost:" + port);
        User demoClient = userRepository.findByUsername("client1").orElseThrow();
        User demoCourier = userRepository.findByUsername("courier1").orElseThrow();

        List<Shipment> created = new ArrayList<>();
        String code1 = "TRK-B1-" + UUID.randomUUID().toString().substring(0, 6);
        String code2 = "TRK-B2-" + UUID.randomUUID().toString().substring(0, 6);
        String missingCode = "TRK-MISSING-" + UUID.randomUUID().toString().substring(0, 6);

        try {
            Shipment s1 = new Shipment(code1, demoClient.getId(), Zone.NORD, Priority.EXPRESS);
            s1.setStatus(ShipmentStatus.IN_TRANSIT);
            s1.setCourierId(demoCourier.getId());
            created.add(shipmentRepository.save(s1));

            Shipment s2 = new Shipment(code2, demoClient.getId(), Zone.SUD, Priority.STANDARD);
            s2.setStatus(ShipmentStatus.DELIVERED);
            s2.setCourierId(demoCourier.getId());
            created.add(shipmentRepository.save(s2));

            // 1. Mixed Request Batch: 2 valid tracking codes, 1 missing code, 1 courier lookup, 1 invalid item
            BatchTrackingRequestDTO batchRequest = new BatchTrackingRequestDTO(List.of(
                    new BatchTrackingItemRequestDTO("req-1", code1, null),
                    new BatchTrackingItemRequestDTO("req-2", code2, null),
                    new BatchTrackingItemRequestDTO("req-3", missingCode, null),
                    new BatchTrackingItemRequestDTO("req-4", null, demoCourier.getId()),
                    new BatchTrackingItemRequestDTO("req-5", null, null)
            ));

            BatchTrackingResponseDTO batchResponse = client.post()
                    .uri("/api/logistics/shipments/batch-status")
                    .body(batchRequest)
                    .retrieve()
                    .body(BatchTrackingResponseDTO.class);

            assertNotNull(batchResponse);
            assertEquals(5, batchResponse.responses().size());

            Map<String, BatchTrackingItemResponseDTO> byId = batchResponse.responses().stream()
                    .collect(Collectors.toMap(BatchTrackingItemResponseDTO::requestId, Function.identity()));

            // req-1: EXPRESS IN_TRANSIT -> 24h
            BatchTrackingItemResponseDTO r1 = byId.get("req-1");
            assertTrue(r1.found());
            assertNull(r1.error());
            assertEquals(1, r1.shipments().size());
            BatchShipmentStatusDTO first = r1.shipments().getFirst();
            assertEquals(code1, first.trackingCode());
            assertEquals(24, first.estimatedDeliveryHours());

            // req-2: DELIVERED -> 0h
            BatchTrackingItemResponseDTO r2 = byId.get("req-2");
            assertTrue(r2.found());
            assertNull(r2.error());
            assertEquals(0, r2.shipments().getFirst().estimatedDeliveryHours());

            // req-3: missing tracking code -> isolated not-found item
            BatchTrackingItemResponseDTO r3 = byId.get("req-3");
            assertFalse(r3.found());
            assertTrue(r3.shipments().isEmpty());
            assertNotNull(r3.error());

            // req-4: courier lookup -> at least 2 shipments
            BatchTrackingItemResponseDTO r4 = byId.get("req-4");
            assertTrue(r4.found());
            assertNull(r4.error());
            assertTrue(r4.shipments().size() >= 2);

            // req-5: invalid item (neither trackingCode nor courierId) -> isolated error
            BatchTrackingItemResponseDTO r5 = byId.get("req-5");
            assertFalse(r5.found());
            assertTrue(r5.shipments().isEmpty());
            assertNotNull(r5.error());

            // 2. Empty batch rejected with 400
            assertThrows(
                    HttpClientErrorException.BadRequest.class,
                    () -> client.post()
                            .uri("/api/logistics/shipments/batch-status")
                            .body(new BatchTrackingRequestDTO(List.of()))
                            .retrieve()
                            .toBodilessEntity()
            );
        } finally {
            if (!created.isEmpty()) {
                shipmentRepository.deleteAll(created);
            }
        }
    }
}
