package com.smartlogistics.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Periodic cleanup daemon for Database Session State:
 * removes abandoned DRAFT shipments whose last interaction exceeded the configured timeout.
 */
@Component
public class DraftSessionCleanupScheduler {

    private final ShipmentService shipmentService;
    private final long draftTimeoutMinutes;

    public DraftSessionCleanupScheduler(
            ShipmentService shipmentService,
            @Value("${smartlogistics.session.draft-timeout-minutes:30}") long draftTimeoutMinutes
    ) {
        this.shipmentService = shipmentService;
        this.draftTimeoutMinutes = draftTimeoutMinutes;
    }

    @Scheduled(fixedDelayString = "${smartlogistics.session.cleanup-interval-ms:300000}")
    public void cleanupAbandonedDrafts() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(draftTimeoutMinutes);
        shipmentService.cleanupExpiredDrafts(cutoff);
    }
}
