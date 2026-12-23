package com.smartlogistics.repository;

import com.smartlogistics.model.Shipment;
import com.smartlogistics.model.ShipmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {
    Optional<Shipment> findByTrackingCode(String trackingCode);

    List<Shipment> findByTrackingCodeIn(List<String> trackingCodes);

    List<Shipment> findByCourierId(Long courierId);

    List<Shipment> findAllByOrderByIdDesc();

    List<Shipment> findByStatusAndLastUpdatedAtBefore(ShipmentStatus status, LocalDateTime cutoff);
}
