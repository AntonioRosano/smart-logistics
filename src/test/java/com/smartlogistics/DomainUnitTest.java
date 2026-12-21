package com.smartlogistics;

import com.smartlogistics.model.DeliveryAuditLog;
import com.smartlogistics.model.IdempotencyRecord;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.User;
import com.smartlogistics.model.Zone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class DomainUnitTest {

    @Test
    void newShipmentStartsAsDraftWithZeroRetries() {
        Shipment shipment = new Shipment("TRK-UNIT-1", 10L, Zone.NORD, Priority.EXPRESS);

        assertEquals("TRK-UNIT-1", shipment.getTrackingCode());
        assertEquals(10L, shipment.getClientId());
        assertEquals(Zone.NORD, shipment.getDestinationZone());
        assertEquals(Priority.EXPRESS, shipment.getPriority());
        assertEquals(ShipmentStatus.DRAFT, shipment.getStatus());
        assertEquals(0, shipment.getRetryCount());
        assertNotNull(shipment.getCreatedAt());
        assertNull(shipment.getCourierId());
        assertNull(shipment.getDeliveredAt());
    }

    @Test
    void parcelLinksToShipment() {
        Shipment shipment = new Shipment("TRK-UNIT-2", 10L, Zone.CENTRO, Priority.STANDARD);
        Parcel parcel = new Parcel(shipment, 2.5, "30x20x15", "Books");

        assertSame(shipment, parcel.getShipment());
        assertEquals(2.5, parcel.getWeightKg());
        assertEquals("30x20x15", parcel.getDimensions());
        assertEquals("Books", parcel.getDescription());
    }

    @Test
    void userAndSupportEntitiesInitializeTimestampsAndFields() {
        User user = new User("mario", "hash", Role.CLIENT);
        assertEquals("mario", user.getUsername());
        assertEquals(Role.CLIENT, user.getRole());

        IdempotencyRecord record = new IdempotencyRecord("key-1", "POST /api/shipments", "{\"ok\":true}");
        assertEquals("key-1", record.getIdempotencyKey());
        assertNotNull(record.getCreatedAt());

        DeliveryAuditLog log = new DeliveryAuditLog(99L, "mario", "CONFIRM", 42L);
        assertEquals(99L, log.getShipmentId());
        assertEquals(42L, log.getExecutionTimeMs());
        assertNotNull(log.getTimestamp());
    }
}
