package com.momentseoul.momentseoul.zone.service;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import com.momentseoul.momentseoul.zone.mapper.ZoneMapper;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ZoneService {

    private final ZoneMapper zoneMapper;

    public Zone verifyZone(double latitude, double longitude) {
        return findZone(latitude, longitude)
                .orElseThrow(() -> new CoreException(ZoneError.OUT_OF_SERVICE_AREA));
    }

    public Optional<Zone> findZone(double latitude, double longitude) {
        validateCoordinate(latitude, longitude);
        return zoneMapper.findByCoordinate(latitude, longitude);
    }

    private void validateCoordinate(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || latitude < -90.0 || latitude > 90.0) {
            throw new CoreException(ZoneError.INVALID_COORDINATE);
        }
        if (!Double.isFinite(longitude) || longitude < -180.0 || longitude > 180.0) {
            throw new CoreException(ZoneError.INVALID_COORDINATE);
        }
    }
}
