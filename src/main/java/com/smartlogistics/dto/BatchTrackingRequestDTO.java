package com.smartlogistics.dto;

import java.util.List;

public record BatchTrackingRequestDTO(
        List<String> trackingCodes,
        Long courierId
) {
}
