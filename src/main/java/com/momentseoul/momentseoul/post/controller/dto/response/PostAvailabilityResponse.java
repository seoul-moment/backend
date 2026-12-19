package com.momentseoul.momentseoul.post.controller.dto.response;

import java.time.OffsetDateTime;

public record PostAvailabilityResponse(
        boolean available,
        OffsetDateTime availableAt
) {

    public static PostAvailabilityResponse availableNow() {
        return new PostAvailabilityResponse(true, null);
    }

    public static PostAvailabilityResponse unavailableUntil(OffsetDateTime availableAt) {
        return new PostAvailabilityResponse(false, availableAt);
    }
}