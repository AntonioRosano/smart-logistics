package com.smartlogistics.service;

import com.smartlogistics.dto.BatchShipmentStatusDTO;
import com.smartlogistics.dto.BatchTrackingRequestDTO;
import com.smartlogistics.dto.BatchTrackingResponseDTO;
import com.smartlogistics.dto.CreateDraftRequestDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ParcelResponseDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.exception.InvalidOperationException;
import com.smartlogistics.exception.ResourceNotFoundException;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Priority;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import com.smartlogistics.model.User;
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
    public ShipmentResponseDTO createDraft(CreateDraftRequestDTO request) {
        if (!userRepository.existsById(request.clientId())) {
            throw new ResourceNotFoundException("Client not found: " + request.clientId());
        }

        String trackingCode = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Shipment shipment = shipmentRepository.save(
                new Shipment(trackingCode, request.clientId(), request.destinationZone(), request.priority())
        );

        List<Parcel> savedParcels = new ArrayList<>();
        if (request.parcels() != null) {
            for (ParcelRequestDTO parcelReq : request.parcels()) {
                Parcel parcel = new Parcel(
                        shipment,
                        parcelReq.weightKg(),
                        parcelReq.dimensions(),
                        parcelReq.description()
                );
                savedParcels.add(parcelRepository.save(parcel));
            }
        }

        return toResponse(shipment, savedParcels);
    }

    @Transactional
    public ShipmentResponseDTO addParcel(Long shipmentId, ParcelRequestDTO request) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        requireDraft(shipment);

        parcelRepository.save(new Parcel(
                shipment,
                request.weightKg(),
                request.dimensions(),
                request.description()
        ));

        return toResponse(shipment, parcelRepository.findByShipmentId(shipmentId));
    }

    @Transactional
    public ShipmentResponseDTO removeParcel(Long shipmentId, Long parcelId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        requireDraft(shipment);

        Parcel parcel = parcelRepository.findById(parcelId)
                .filter(p -> p.getShipment().getId().equals(shipmentId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Parcel " + parcelId + " not found in shipment " + shipmentId
                ));

        parcelRepository.delete(parcel);
        return toResponse(shipment, parcelRepository.findByShipmentId(shipmentId));
    }

    @Transactional
    public ShipmentResponseDTO confirmShipment(Long shipmentId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        List<Parcel> parcels = parcelRepository.findByShipmentId(shipmentId);
        validateConfirmable(shipment, parcels.size());

        shipment.setStatus(ShipmentStatus.CONFIRMED);
        Shipment saved = shipmentRepository.save(shipment);
        return toResponse(saved, parcels);
    }

    @Transactional(readOnly = true)
    public ShipmentResponseDTO getShipment(Long shipmentId) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        List<Parcel> parcels = parcelRepository.findByShipmentId(shipmentId);
        return toResponse(shipment, parcels);
    }

    @Transactional
    public ShipmentResponseDTO assignCourier(Long shipmentId, Long courierId) {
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
        Shipment saved = shipmentRepository.save(shipment);
        return toResponse(saved, parcelRepository.findByShipmentId(shipmentId));
    }

    @Transactional
    public ShipmentResponseDTO updateStatus(Long shipmentId, ShipmentStatus targetStatus) {
        Shipment shipment = findShipmentOrThrow(shipmentId);
        applyStatusTransition(shipment, targetStatus);
        Shipment saved = shipmentRepository.save(shipment);
        return toResponse(saved, parcelRepository.findByShipmentId(shipmentId));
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
    public BatchTrackingResponseDTO getBatchStatus(BatchTrackingRequestDTO request) {
        boolean hasCodes = request.trackingCodes() != null && !request.trackingCodes().isEmpty();
        boolean hasCourier = request.courierId() != null;

        if (!hasCodes && !hasCourier) {
            throw new InvalidOperationException("Provide either trackingCodes or courierId");
        }

        List<Shipment> found;
        List<String> notFound;
        if (hasCodes) {
            found = shipmentRepository.findByTrackingCodeIn(request.trackingCodes());
            Set<String> foundCodes = found.stream()
                    .map(Shipment::getTrackingCode)
                    .collect(Collectors.toSet());
            notFound = request.trackingCodes().stream()
                    .distinct()
                    .filter(code -> !foundCodes.contains(code))
                    .toList();
        } else {
            found = shipmentRepository.findByCourierId(request.courierId());
            notFound = List.of();
        }

        List<BatchShipmentStatusDTO> items = found.stream()
                .map(s -> new BatchShipmentStatusDTO(
                        s.getTrackingCode(),
                        s.getStatus(),
                        s.getDestinationZone(),
                        s.getPriority(),
                        s.getCourierId(),
                        s.getRetryCount(),
                        estimateDeliveryHours(s)
                ))
                .toList();

        return new BatchTrackingResponseDTO(items, notFound);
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

    private ShipmentResponseDTO toResponse(Shipment shipment, List<Parcel> parcels) {
        List<ParcelResponseDTO> parcelDtos = parcels.stream()
                .map(p -> new ParcelResponseDTO(p.getId(), p.getWeightKg(), p.getDimensions(), p.getDescription()))
                .toList();

        return new ShipmentResponseDTO(
                shipment.getId(),
                shipment.getTrackingCode(),
                shipment.getClientId(),
                shipment.getCourierId(),
                shipment.getDestinationZone(),
                shipment.getPriority(),
                shipment.getStatus(),
                shipment.getRetryCount(),
                shipment.getCreatedAt(),
                shipment.getDeliveredAt(),
                parcelDtos
        );
    }
}
