package com.smartlogistics;

import com.smartlogistics.exception.InvalidOperationException;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.Zone;
import com.smartlogistics.service.ShipmentService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShipmentRulesUnitTest {

    @Test
    void confirmedToInTransitRequiresAssignedCourier() {
        Shipment shipment = new Shipment("TRK-RULE-1", 1L, Zone.NORD, Priority.STANDARD);
        shipment.setStatus(ShipmentStatus.CONFIRMED);

        assertThrows(
                InvalidOperationException.class,
                () -> ShipmentService.applyStatusTransition(shipment, ShipmentStatus.IN_TRANSIT)
        );

        shipment.setCourierId(2L);
        ShipmentService.applyStatusTransition(shipment, ShipmentStatus.IN_TRANSIT);
        assertEquals(ShipmentStatus.IN_TRANSIT, shipment.getStatus());
    }

    @Test
    void inTransitToFailedIncrementsRetryAndAllowsRedeliveryToDelivered() {
        Shipment shipment = new Shipment("TRK-RULE-2", 1L, Zone.CENTRO, Priority.EXPRESS);
        shipment.setStatus(ShipmentStatus.CONFIRMED);
        shipment.setCourierId(2L);

        ShipmentService.applyStatusTransition(shipment, ShipmentStatus.IN_TRANSIT);
        ShipmentService.applyStatusTransition(shipment, ShipmentStatus.FAILED);
        assertEquals(ShipmentStatus.FAILED, shipment.getStatus());
        assertEquals(1, shipment.getRetryCount());
        assertNull(shipment.getDeliveredAt());

        ShipmentService.applyStatusTransition(shipment, ShipmentStatus.IN_TRANSIT);
        ShipmentService.applyStatusTransition(shipment, ShipmentStatus.DELIVERED);
        assertEquals(ShipmentStatus.DELIVERED, shipment.getStatus());
        assertNotNull(shipment.getDeliveredAt());
    }

    @Test
    void rejectsIllegalTransitions() {
        Shipment draft = new Shipment("TRK-RULE-3", 1L, Zone.SUD, Priority.STANDARD);
        assertThrows(
                InvalidOperationException.class,
                () -> ShipmentService.applyStatusTransition(draft, ShipmentStatus.DELIVERED)
        );

        draft.setStatus(ShipmentStatus.DELIVERED);
        assertThrows(
                InvalidOperationException.class,
                () -> ShipmentService.applyStatusTransition(draft, ShipmentStatus.IN_TRANSIT)
        );
    }

    @Test
    void estimatesDeliveryHoursByStatusAndPriority() {
        Shipment express = new Shipment("TRK-EST-1", 1L, Zone.NORD, Priority.EXPRESS);
        Shipment standard = new Shipment("TRK-EST-2", 1L, Zone.SUD, Priority.STANDARD);
        Shipment delivered = new Shipment("TRK-EST-3", 1L, Zone.CENTRO, Priority.EXPRESS);
        delivered.setStatus(ShipmentStatus.DELIVERED);

        assertEquals(24, ShipmentService.estimateDeliveryHours(express));
        assertEquals(72, ShipmentService.estimateDeliveryHours(standard));
        assertEquals(0, ShipmentService.estimateDeliveryHours(delivered));
    }

    @Test
    void validatesDraftAndConfirmableRules() {
        Shipment draft = new Shipment("TRK-VAL-1", 1L, Zone.NORD, Priority.STANDARD);

        assertThrows(
                InvalidOperationException.class,
                () -> ShipmentService.validateConfirmable(draft, 0)
        );

        ShipmentService.validateConfirmable(draft, 1);

        draft.setStatus(ShipmentStatus.CONFIRMED);
        assertThrows(
                InvalidOperationException.class,
                () -> ShipmentService.requireDraft(draft)
        );
        assertThrows(
                InvalidOperationException.class,
                () -> ShipmentService.validateConfirmable(draft, 1)
        );
    }
}
