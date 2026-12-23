package com.smartlogistics.repository;

import com.smartlogistics.model.Parcel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParcelRepository extends JpaRepository<Parcel, Long> {
    List<Parcel> findByShipmentId(Long shipmentId);

    List<Parcel> findByShipmentIdIn(List<Long> shipmentIds);
}
