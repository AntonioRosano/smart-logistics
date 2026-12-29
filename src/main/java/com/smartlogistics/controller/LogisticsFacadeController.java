package com.smartlogistics.controller;

import com.smartlogistics.dto.AssignCourierRequestDTO;
import com.smartlogistics.dto.CreateDraftRequestDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.dto.UpdateStatusRequestDTO;
import com.smartlogistics.dto.UserSummaryDTO;
import com.smartlogistics.exception.AuthenticationException;
import com.smartlogistics.model.Role;
import com.smartlogistics.security.AuthenticatedUser;
import com.smartlogistics.security.RequireAccess;
import com.smartlogistics.security.SecurityContext;
import com.smartlogistics.service.ShipmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Remote Facade exposing coarse-grained REST operations over ShipmentService.
 * Extracts inputs from request DTOs and delegates response DTO assembly to
 * ShipmentAssembler.
 */
@RestController
@RequestMapping("/api/logistics")
public class LogisticsFacadeController {

        private final ShipmentService shipmentService;
        private final ShipmentAssembler shipmentAssembler;

        public LogisticsFacadeController(
                        ShipmentService shipmentService,
                        ShipmentAssembler shipmentAssembler) {
                this.shipmentService = shipmentService;
                this.shipmentAssembler = shipmentAssembler;
        }

        // List all shipments
        @GetMapping("/shipments")
        @RequireAccess(roles = { Role.ADMIN })
        public List<ShipmentResponseDTO> listShipments() {
                return shipmentService.listShipments().stream()
                                .map(shipmentAssembler::toShipmentResponseDTO)
                                .toList();
        }

        // List all users (clients and couriers)
        @GetMapping("/users")
        @RequireAccess(roles = { Role.ADMIN })
        public List<UserSummaryDTO> listUsers() { // UserSummaryDTO is used to display the user's information in
                                                  // frontend
                return shipmentService.listUsers().stream()
                                .map(shipmentAssembler::toUserSummaryDTO)
                                .toList();
        }

        // Create a new shipment in draft mode
        @PostMapping("/shipments/draft")
        @ResponseStatus(HttpStatus.CREATED)
        @RequireAccess(roles = { Role.CLIENT })
        public ShipmentResponseDTO createDraft(@Valid @RequestBody CreateDraftRequestDTO request) {
                AuthenticatedUser currentUser = SecurityContext.getCurrentUser();
                if (currentUser == null) {
                        throw new AuthenticationException("Authentication required");
                }
                ShipmentService.ShipmentDetails details = shipmentService.createDraft(
                                currentUser.userId(),
                                request.destinationZone(),
                                request.priority(),
                                shipmentAssembler.toParcelDataList(request.parcels()));
                return shipmentAssembler.toShipmentResponseDTO(details);
        }

        // Add a new parcel to a shipment
        @PostMapping("/shipments/{id}/parcels")
        @ResponseStatus(HttpStatus.CREATED)
        @RequireAccess(roles = { Role.CLIENT }, checkOwnership = true)
        public ShipmentResponseDTO addParcel(
                        @PathVariable Long id,
                        @Valid @RequestBody ParcelRequestDTO request) {
                ShipmentService.ShipmentDetails details = shipmentService.addParcel(
                                id,
                                request.weightKg(),
                                request.dimensions(),
                                request.description());
                return shipmentAssembler.toShipmentResponseDTO(details);
        }

        // Remove a parcel from a shipment
        @DeleteMapping("/shipments/{id}/parcels/{parcelId}")
        @RequireAccess(roles = { Role.CLIENT }, checkOwnership = true)
        public ShipmentResponseDTO removeParcel(
                        @PathVariable Long id,
                        @PathVariable Long parcelId) {
                return shipmentAssembler.toShipmentResponseDTO(
                                shipmentService.removeParcel(id, parcelId));
        }

        // Delete a shipment in draft mode
        @DeleteMapping("/shipments/{id}")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        @RequireAccess(roles = { Role.CLIENT, Role.ADMIN }, checkOwnership = true)
        public void cancelDraft(@PathVariable Long id) {
                shipmentService.cancelDraft(id);
        }

        // Confirm a shipment in draft mode
        @PostMapping("/shipments/{id}/confirm")
        @RequireAccess(roles = { Role.CLIENT }, checkOwnership = true)
        public ShipmentResponseDTO confirmShipment(@PathVariable Long id) {
                return shipmentAssembler.toShipmentResponseDTO(
                                shipmentService.confirmShipment(id));
        }

        // Get a shipment by id
        @GetMapping("/shipments/{id}")
        @RequireAccess(roles = { Role.CLIENT, Role.COURIER, Role.ADMIN }, checkOwnership = true)
        public ShipmentResponseDTO getShipment(@PathVariable Long id) {
                return shipmentAssembler.toShipmentResponseDTO(
                                shipmentService.getShipment(id));
        }

        // Assign a courier to a shipment
        @PutMapping("/shipments/{id}/assign")
        @RequireAccess(roles = { Role.ADMIN })
        public ShipmentResponseDTO assignCourier(
                        @PathVariable Long id,
                        @Valid @RequestBody AssignCourierRequestDTO request) {
                return shipmentAssembler.toShipmentResponseDTO(
                                shipmentService.assignCourier(id, request.courierId()));
        }

        // Update the status of a shipment
        @PutMapping("/shipments/{id}/status")
        @RequireAccess(roles = { Role.COURIER, Role.ADMIN }, checkOwnership = true)
        public ShipmentResponseDTO updateStatus(
                        @PathVariable Long id,
                        @Valid @RequestBody UpdateStatusRequestDTO request) {
                return shipmentAssembler.toShipmentResponseDTO(
                                shipmentService.updateStatus(id, request.status()));
        }
}
