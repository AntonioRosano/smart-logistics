package com.smartlogistics;

import com.smartlogistics.model.DeliveryAuditLog;
import com.smartlogistics.model.IdempotencyRecord;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.DeliveryAuditLogRepository;
import com.smartlogistics.repository.IdempotencyRecordRepository;
import com.smartlogistics.repository.ParcelRepository;
import com.smartlogistics.repository.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class DomainPersistenceTest {

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private DeliveryAuditLogRepository deliveryAuditLogRepository;

    @Test
    void persistsShipmentWithParcels() {
        String tracking = "TRK-TEST-" + UUID.randomUUID();
        Shipment savedShipment = null;
        List<Parcel> savedParcels = List.of();
        try {
            savedShipment = shipmentRepository.save(
                    new Shipment(tracking, 1L, Zone.SUD, Priority.EXPRESS)
            );
            Parcel p1 = parcelRepository.save(new Parcel(savedShipment, 1.5, "20x20x10", "Electronics"));
            Parcel p2 = parcelRepository.save(new Parcel(savedShipment, 3.0, "40x30x20", "Clothing"));
            savedParcels = List.of(p1, p2);

            Shipment found = shipmentRepository.findByTrackingCode(tracking).orElseThrow();
            assertEquals(ShipmentStatus.DRAFT, found.getStatus());
            assertEquals(Zone.SUD, found.getDestinationZone());
            assertEquals(2, parcelRepository.findByShipmentId(found.getId()).size());
        } finally {
            if (!savedParcels.isEmpty()) {
                parcelRepository.deleteAll(savedParcels);
            }
            if (savedShipment != null) {
                shipmentRepository.delete(savedShipment);
            }
        }
    }

    @Test
    void persistsIdempotencyRecordAndAuditLog() {
        String key = "idem-test-" + UUID.randomUUID();
        DeliveryAuditLog savedLog = null;
        try {
            idempotencyRecordRepository.save(
                    new IdempotencyRecord(key, "POST /api/logistics/shipments/1/confirm", "{\"status\":\"CONFIRMED\"}")
            );
            savedLog = deliveryAuditLogRepository.save(
                    new DeliveryAuditLog(1L, "client1", "CONFIRM_SHIPMENT", 15L)
            );

            IdempotencyRecord foundRecord = idempotencyRecordRepository.findById(key).orElseThrow();
            assertEquals("{\"status\":\"CONFIRMED\"}", foundRecord.getResponsePayload());

            DeliveryAuditLog foundLog = deliveryAuditLogRepository.findById(savedLog.getId()).orElseThrow();
            assertNotNull(foundLog.getTimestamp());
            assertEquals("CONFIRM_SHIPMENT", foundLog.getAction());
        } finally {
            idempotencyRecordRepository.deleteById(key);
            if (savedLog != null) {
                deliveryAuditLogRepository.delete(savedLog);
            }
        }
    }
}
