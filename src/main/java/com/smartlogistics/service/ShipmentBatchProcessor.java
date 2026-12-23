package com.smartlogistics.service;

import com.smartlogistics.exception.InvalidOperationException;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.repository.ShipmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Server-side Batch Processor for the Request Batch pattern.
 * Receives a batch of individual requests correlated by requestId, minimizes database round-trips,
 * processes each item with isolated error handling, and returns correlated responses.
 */
@Service
public class ShipmentBatchProcessor {

    public record BatchItemCommand(String requestId, String trackingCode, Long courierId) {
    }

    public record BatchItemResult(
            String requestId,
            boolean found,
            List<Shipment> shipments,
            String error
    ) {
    }

    private final ShipmentRepository shipmentRepository;

    public ShipmentBatchProcessor(ShipmentRepository shipmentRepository) {
        this.shipmentRepository = shipmentRepository;
    }

    @Transactional(readOnly = true)
    public List<BatchItemResult> processBatch(List<BatchItemCommand> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new InvalidOperationException("Batch must contain at least one request");
        }

        // Prefetch all requested tracking codes in a single SQL query
        List<String> requestedCodes = requests.stream()
                .map(BatchItemCommand::trackingCode)
                .filter(code -> code != null && !code.isBlank())
                .distinct()
                .toList();

        Map<String, Shipment> shipmentsByCode = requestedCodes.isEmpty()
                ? Map.of()
                : shipmentRepository.findByTrackingCodeIn(requestedCodes).stream()
                        .collect(Collectors.toMap(Shipment::getTrackingCode, Function.identity()));

        Map<Long, List<Shipment>> shipmentsByCourier = new HashMap<>();

        List<BatchItemResult> results = new ArrayList<>(requests.size());
        for (BatchItemCommand item : requests) {
            results.add(processSingleItem(item, shipmentsByCode, shipmentsByCourier));
        }
        return results;
    }

    private BatchItemResult processSingleItem(
            BatchItemCommand item,
            Map<String, Shipment> shipmentsByCode,
            Map<Long, List<Shipment>> shipmentsByCourier
    ) {
        boolean hasCode = item.trackingCode() != null && !item.trackingCode().isBlank();
        boolean hasCourier = Objects.nonNull(item.courierId());

        if (!hasCode && !hasCourier) {
            return new BatchItemResult(
                    item.requestId(),
                    false,
                    List.of(),
                    "Provide either trackingCode or courierId"
            );
        }

        if (hasCode) {
            Shipment shipment = shipmentsByCode.get(item.trackingCode());
            if (shipment == null) {
                return new BatchItemResult(
                        item.requestId(),
                        false,
                        List.of(),
                        "Shipment not found: " + item.trackingCode()
                );
            }
            return new BatchItemResult(item.requestId(), true, List.of(shipment), null);
        }

        List<Shipment> courierShipments = shipmentsByCourier.computeIfAbsent(
                item.courierId(),
                shipmentRepository::findByCourierId
        );
        return new BatchItemResult(
                item.requestId(),
                !courierShipments.isEmpty(),
                courierShipments,
                null
        );
    }
}
