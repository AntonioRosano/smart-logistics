package com.smartlogistics.controller;

import com.smartlogistics.dto.AssignCourierRequestDTO;
import com.smartlogistics.dto.BatchTrackingRequestDTO;
import com.smartlogistics.dto.BatchTrackingResponseDTO;
import com.smartlogistics.dto.CreateDraftRequestDTO;
import com.smartlogistics.dto.ParcelRequestDTO;
import com.smartlogistics.dto.ShipmentResponseDTO;
import com.smartlogistics.dto.UpdateStatusRequestDTO;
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

@RestController
@RequestMapping("/api/logistics/shipments")
public class LogisticsFacadeController {

    private final ShipmentService shipmentService;

    public LogisticsFacadeController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @PostMapping("/draft")
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentResponseDTO createDraft(@Valid @RequestBody CreateDraftRequestDTO request) {
        return shipmentService.createDraft(request);
    }

    @PostMapping("/{id}/parcels")
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentResponseDTO addParcel(
            @PathVariable Long id,
            @Valid @RequestBody ParcelRequestDTO request
    ) {
        return shipmentService.addParcel(id, request);
    }

    @DeleteMapping("/{id}/parcels/{parcelId}")
    public ShipmentResponseDTO removeParcel(
            @PathVariable Long id,
            @PathVariable Long parcelId
    ) {
        return shipmentService.removeParcel(id, parcelId);
    }

    @PostMapping("/{id}/confirm")
    public ShipmentResponseDTO confirmShipment(@PathVariable Long id) {
        return shipmentService.confirmShipment(id);
    }

    @GetMapping("/{id}")
    public ShipmentResponseDTO getShipment(@PathVariable Long id) {
        return shipmentService.getShipment(id);
    }

    @PutMapping("/{id}/assign")
    public ShipmentResponseDTO assignCourier(
            @PathVariable Long id,
            @Valid @RequestBody AssignCourierRequestDTO request
    ) {
        return shipmentService.assignCourier(id, request.courierId());
    }

    @PutMapping("/{id}/status")
    public ShipmentResponseDTO updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequestDTO request
    ) {
        return shipmentService.updateStatus(id, request.status());
    }

    @PostMapping("/batch-status")
    public BatchTrackingResponseDTO getBatchStatus(@RequestBody BatchTrackingRequestDTO request) {
        return shipmentService.getBatchStatus(request);
    }
}
