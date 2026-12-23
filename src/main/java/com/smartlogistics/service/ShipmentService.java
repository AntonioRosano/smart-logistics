package com.smartlogistics.service;

import com.smartlogistics.exception.InvalidOperationException;
import com.smartlogistics.exception.ResourceNotFoundException;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.User;
import com.smartlogistics.model.Zone;
import com.smartlogistics.repository.ParcelRepository;
import com.smartlogistics.repository.ShipmentRepository;
import com.smartlogistics.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ShipmentService {

    public record ParcelData(Double weightKg, String dimensions, String description) {
    }

    public record ShipmentDetails(Shipment shipment, List<Parcel> parcels) {
    }

    public record BatchLookupResult(List<Shipment> shipments, List<String> notFoundTrackingCodes) {
    }

    private final ShipmentRepository shipmentRepository;
    private final ParcelRepository parcelRepository;
    private final UserRepository userRepository;

    public ShipmentService(
            ShipmentRepository shipmentRepository,
            ParcelRepository parcelRepository,
            UserRepository userRepository
    ) {
        this.shipmentRepository = shipmentRepository;
        this.parcelRepository = parcelRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ShipmentDetails createDraft(
            Long clientId,
            Zone destinationZone,
            Priority priority,
            List<ParcelData> parcels
    ) {
        if (!userRepository.existsById(clientId)) {
            throw new ResourceNotFoundException("Client not found: " + clientId);
        }

        String trackingCode = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Shipment shipment = shipmentRepository.save(
                new Shipment(trackingCode, clientId, destinationZone, priority)
        );

        List<Parcel> savedParcels = new ArrayList<>();
        if (parcels != null) {
            for (ParcelData parcelData : parcels) {
                Parcel parcel = new Parcel(
                        shipment,
                        parcelData.weightKg(),
                        parcelData.dimensions(),
                        parcelData.description()
                );
                savedParcels.add(parcelRepository.save(parcel));
            }
        }

        return new ShipmentDetails(shipment, savedParcels);
    }

    @Transactional
    public ShipmentDetails addParcel(
            Long shipmentId,
            Double weightKg,
            String dimensions,
            String description
    ) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        requireDraft(shipment);

        parcelRepository.save(new Parcel(shipment, weightKg, dimensions, description));
        shipment.touch();
        Shipment saved = shipmentRepository.save(shipment);

        return new ShipmentDetails(saved, parcelRepository.findByShipmentId(shipmentId));
    }

    @Transactional
    public ShipmentDetails removeParcel(Long shipmentId, Long parcelId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        requireDraft(shipment);

        Parcel parcel = parcelRepository.findById(parcelId)
                .filter(p -> p.getShipment().getId().equals(shipmentId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Parcel " + parcelId + " not found in shipment " + shipmentId
                ));

        parcelRepository.delete(parcel);
        shipment.touch();
        Shipment saved = shipmentRepository.save(shipment);

        return new ShipmentDetails(saved, parcelRepository.findByShipmentId(shipmentId));
    }

    @Transactional
    public void cancelDraft(Long shipmentId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        requireDraft(shipment);

        parcelRepository.deleteAll(parcelRepository.findByShipmentId(shipmentId));
        shipmentRepository.delete(shipment);
    }

    @Transactional
    public int cleanupExpiredDrafts(LocalDateTime cutoff) {
        List<Shipment> expiredDrafts = shipmentRepository.findByStatusAndLastUpdatedAtBefore(
                ShipmentStatus.DRAFT,
                cutoff
        );
        for (Shipment draft : expiredDrafts) {
            parcelRepository.deleteAll(parcelRepository.findByShipmentId(draft.getId()));
            shipmentRepository.delete(draft);
        }
        return expiredDrafts.size();
    }

    @Transactional
    public ShipmentDetails confirmShipment(Long shipmentId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        List<Parcel> parcels = parcelRepository.findByShipmentId(shipmentId);
        validateConfirmable(shipment, parcels.size());

        shipment.setStatus(ShipmentStatus.CONFIRMED);
        shipment.touch();
        Shipment saved = shipmentRepository.save(shipment);
        return new ShipmentDetails(saved, parcels);
    }

    @Transactional(readOnly = true)
    public ShipmentDetails getShipment(Long shipmentId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        List<Parcel> parcels = parcelRepository.findByShipmentId(shipmentId);
        return new ShipmentDetails(shipment, parcels);
    }

    @Transactional
    public ShipmentDetails assignCourier(Long shipmentId, Long courierId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        if (shipment.getStatus() != ShipmentStatus.CONFIRMED) {
            throw new InvalidOperationException(
                    "Can assign courier only to CONFIRMED shipment (current: " + shipment.getStatus() + ")"
            );
        }

        User courier = userRepository.findById(courierId)
                .orElseThrow(() -> new ResourceNotFoundException("Courier not found: " + courierId));
        if (courier.getRole() != Role.COURIER) {
            throw new InvalidOperationException("User " + courierId + " is not a COURIER");
        }

        shipment.setCourierId(courierId);
        shipment.touch();
        Shipment saved = shipmentRepository.save(shipment);
        return new ShipmentDetails(saved, parcelRepository.findByShipmentId(shipmentId));
    }

    @Transactional
    public ShipmentDetails updateStatus(Long shipmentId, ShipmentStatus targetStatus) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        applyStatusTransition(shipment, targetStatus);
        shipment.touch();
        Shipment saved = shipmentRepository.save(shipment);
        return new ShipmentDetails(saved, parcelRepository.findByShipmentId(shipmentId));
    }

    public static void applyStatusTransition(Shipment shipment, ShipmentStatus targetStatus) {
        ShipmentStatus current = shipment.getStatus();
        if ((current == ShipmentStatus.CONFIRMED || current == ShipmentStatus.FAILED)
                && targetStatus == ShipmentStatus.IN_TRANSIT) {
            if (shipment.getCourierId() == null) {
                throw new InvalidOperationException("Cannot move shipment to IN_TRANSIT without an assigned courier");
            }
            shipment.setStatus(ShipmentStatus.IN_TRANSIT);
            return;
        }
        if (current == ShipmentStatus.IN_TRANSIT && targetStatus == ShipmentStatus.DELIVERED) {
            shipment.setStatus(ShipmentStatus.DELIVERED);
            shipment.setDeliveredAt(LocalDateTime.now());
            return;
        }
        if (current == ShipmentStatus.IN_TRANSIT && targetStatus == ShipmentStatus.FAILED) {
            shipment.setStatus(ShipmentStatus.FAILED);
            shipment.setRetryCount(shipment.getRetryCount() + 1);
            return;
        }
        throw new InvalidOperationException(
                "Invalid status transition from " + current + " to " + targetStatus
        );
    }

    @Transactional(readOnly = true)
    public BatchLookupResult getBatchStatus(List<String> trackingCodes, Long courierId) {
        boolean hasCodes = trackingCodes != null && !trackingCodes.isEmpty();
        boolean hasCourier = courierId != null;

        if (!hasCodes && !hasCourier) {
            throw new InvalidOperationException("Provide either trackingCodes or courierId");
        }

        List<Shipment> found;
        List<String> notFound;
        if (hasCodes) {
            found = shipmentRepository.findByTrackingCodeIn(trackingCodes);
            Set<String> foundCodes = found.stream()
                    .map(Shipment::getTrackingCode)
                    .collect(Collectors.toSet());
            notFound = trackingCodes.stream()
                    .distinct()
                    .filter(code -> !foundCodes.contains(code))
                    .toList();
        } else {
            found = shipmentRepository.findByCourierId(courierId);
            notFound = List.of();
        }

        return new BatchLookupResult(found, notFound);
    }

    public static int estimateDeliveryHours(Shipment shipment) {
        if (shipment.getStatus() == ShipmentStatus.DELIVERED) {
            return 0;
        }
        return shipment.getPriority() == Priority.EXPRESS ? 24 : 72;
    }

    private Shipment findShipmentOrThrow(Long shipmentId) {
        return shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentId));
    }

    public static void requireDraft(Shipment shipment) {
        if (shipment.getStatus() != ShipmentStatus.DRAFT) {
            throw new InvalidOperationException(
                    "Operation allowed only in DRAFT status (current: " + shipment.getStatus() + ")"
            );
        }
    }

    public static void validateConfirmable(Shipment shipment, int parcelCount) {
        requireDraft(shipment);
        if (parcelCount <= 0) {
            throw new InvalidOperationException("Cannot confirm a shipment with no parcels");
        }
    }
}
