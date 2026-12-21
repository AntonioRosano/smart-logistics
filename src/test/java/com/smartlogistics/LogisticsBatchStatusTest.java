package com.smartlogistics;

import com.smartlogistics.dto.BatchShipmentStatusDTO;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
    void batchStatusByTrackingCodesAndCourierId() {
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

            // 1. Batch lookup by trackingCodes (with 1 missing code)
            BatchTrackingResponseDTO byCodes = client.post()
                    .uri("/api/logistics/shipments/batch-status")
                    .body(new BatchTrackingRequestDTO(List.of(code1, code2, missingCode), null))
                    .retrieve()
                    .body(BatchTrackingResponseDTO.class);

            assertNotNull(byCodes);
            assertEquals(2, byCodes.shipments().size());
            assertEquals(List.of(missingCode), byCodes.notFoundTrackingCodes());

            BatchShipmentStatusDTO first = byCodes.shipments().stream()
                    .filter(item -> item.trackingCode().equals(code1))
                    .findFirst()
                    .orElseThrow();
            assertEquals(24, first.estimatedDeliveryHours());

            BatchShipmentStatusDTO second = byCodes.shipments().stream()
                    .filter(item -> item.trackingCode().equals(code2))
                    .findFirst()
                    .orElseThrow();
            assertEquals(0, second.estimatedDeliveryHours());

            // 2. Batch lookup by courierId
            BatchTrackingResponseDTO byCourier = client.post()
                    .uri("/api/logistics/shipments/batch-status")
                    .body(new BatchTrackingRequestDTO(null, demoCourier.getId()))
                    .retrieve()
                    .body(BatchTrackingResponseDTO.class);

            assertNotNull(byCourier);
            assertTrue(byCourier.shipments().size() >= 2);
            assertTrue(byCourier.notFoundTrackingCodes().isEmpty());

            // 3. Empty request rejected with 400
            assertThrows(
                    HttpClientErrorException.BadRequest.class,
                    () -> client.post()
                            .uri("/api/logistics/shipments/batch-status")
                            .body(new BatchTrackingRequestDTO(List.of(), null))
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
