package com.smartlogistics;

import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.ParcelRepository;
import com.smartlogistics.repository.ShipmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class DomainPersistenceTest {

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private ParcelRepository parcelRepository;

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
}
