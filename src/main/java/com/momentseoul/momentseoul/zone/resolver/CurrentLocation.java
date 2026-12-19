package com.momentseoul.momentseoul.zone.resolver;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;

public record CurrentLocation(
        Double latitude,
        Double longitude,
        Zone zone
) {

    public static CurrentLocation empty() {
        return new CurrentLocation(null, null, null);
    }

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    public Zone requireZone() {
        if (!hasCoordinates()) {
            throw new CoreException(ZoneError.MISSING_LOCATION_HEADER);
        }
        if (zone == null) {
            throw new CoreException(ZoneError.OUT_OF_SERVICE_AREA);
        }
        return zone;
    }
}
