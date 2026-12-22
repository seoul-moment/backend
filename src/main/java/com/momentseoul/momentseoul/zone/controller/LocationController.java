package com.momentseoul.momentseoul.zone.controller;

import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.zone.LocationControllerDoc;
import com.momentseoul.momentseoul.zone.controller.dto.response.CurrentLocationResponse;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentZone;
import com.momentseoul.momentseoul.zone.service.LocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/locations")
@RequiredArgsConstructor
public class LocationController implements LocationControllerDoc {

    private final LocationService locationService;

    @Override
    @GetMapping("/current")
    public ApiResponse<CurrentLocationResponse> getCurrentLocation(
            @LoginMemberId Long memberId,
            @CurrentZone(required = false) Zone zone
    ) {
        return ApiResponse.success(locationService.getCurrentLocation(memberId, zone));
    }
}
