package com.smartlogistics.controller;

import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ParcelResponseDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.dto.UserSummaryDTO;
import com.smartlogistics.model.Parcel;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.User;
import com.smartlogistics.service.ShipmentService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Assembler for the Remote Facade + DTO pattern.
 * Converts between transport DTOs and domain/service data structures so that
 * ShipmentService and the domain model remain DTO-free.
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

    public UserSummaryDTO toUserSummaryDTO(User user) {
        return new UserSummaryDTO(
                user.getId(),
                user.getUsername(),
                user.getRole()
        );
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
