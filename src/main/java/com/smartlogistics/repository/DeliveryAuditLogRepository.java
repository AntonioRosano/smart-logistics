package com.smartlogistics.repository;

import com.smartlogistics.model.DeliveryAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryAuditLogRepository extends JpaRepository<DeliveryAuditLog, Long> {
}
