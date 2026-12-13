package com.momentseoul.momentseoul.zone.domain;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Zone {
    private Long zoneId;
    private String zoneName;
}
