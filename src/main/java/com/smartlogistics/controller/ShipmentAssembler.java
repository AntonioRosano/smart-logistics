package com.smartlogistics.controller;

import com.smartlogistics.dto.BatchShipmentStatusDTO;
import com.smartlogistics.dto.BatchTrackingResponseDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ParcelResponseDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.service.ShipmentService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Assembler for the Remote Facade + DTO pattern.
 * Converts between transport DTOs and domain/service data structures so that
 * ShipmentService and the domain model remain completely decoupled from DTOs.
 */
@Component
public class ShipmentAssembler {

    public List<ShipmentService.ParcelData> toParcelDataList(List<ParcelRequestDTO> parcelRequests) {
        if (parcelRequests == null) {
            return List.of();
        }
        return parcelRequests.stream()
                .map(p -> new ShipmentService.ParcelData(p.weightKg(), p.dimensions(), p.description()))
                .toList();
    }

    public ShipmentResponseDTO toShipmentResponseDTO(ShipmentService.ShipmentDetails details) {
        Shipment shipment = details.shipment();
        List<ParcelResponseDTO> parcelDtos = details.parcels().stream()
                .map(this::toParcelResponseDTO)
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

    public BatchTrackingResponseDTO toBatchTrackingResponseDTO(ShipmentService.BatchLookupResult result) {
        List<BatchShipmentStatusDTO> items = result.shipments().stream()
                .map(s -> new BatchShipmentStatusDTO(
                        s.getTrackingCode(),
                        s.getStatus(),
                        s.getDestinationZone(),
                        s.getPriority(),
                        s.getCourierId(),
                        s.getRetryCount(),
                        ShipmentService.estimateDeliveryHours(s)
                ))
                .toList();

        return new BatchTrackingResponseDTO(items, result.notFoundTrackingCodes());
    }

    private ParcelResponseDTO toParcelResponseDTO(Parcel parcel) {
        return new ParcelResponseDTO(
                parcel.getId(),
                parcel.getWeightKg(),
                parcel.getDimensions(),
                parcel.getDescription()
        );
    }
}
