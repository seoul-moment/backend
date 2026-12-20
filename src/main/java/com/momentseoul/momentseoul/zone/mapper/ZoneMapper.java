package com.momentseoul.momentseoul.zone.mapper;

import com.momentseoul.momentseoul.zone.domain.Zone;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface ZoneMapper {
    Optional<Zone> findById(@Param("zoneId") Long zoneId);

    Optional<Zone> findByCoordinate(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude
    );
}