package com.momentseoul.momentseoul.zone.resolver;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@Component
@RequiredArgsConstructor
public class CurrentZoneArgumentResolver implements HandlerMethodArgumentResolver {

    private final ZoneService zoneService;

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        if (!parameter.hasParameterAnnotation(CurrentZone.class)) {
            return false;
        }
        Class<?> parameterType = parameter.getParameterType();
        return Zone.class.isAssignableFrom(parameterType)
                || CurrentLocation.class.isAssignableFrom(parameterType);
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory
    ) {
        CurrentZone annotation = parameter.getParameterAnnotation(CurrentZone.class);
        boolean required = annotation == null || annotation.required();
        boolean headerRequired = annotation == null || annotation.headerRequired();

        String latitudeHeader = webRequest.getHeader("X-Latitude");
        String longitudeHeader = webRequest.getHeader("X-Longitude");

        boolean latitudeBlank = latitudeHeader == null || latitudeHeader.isBlank();
        boolean longitudeBlank = longitudeHeader == null || longitudeHeader.isBlank();

        if (latitudeBlank && longitudeBlank && !headerRequired) {
            return isCurrentLocation(parameter) ? CurrentLocation.empty() : null;
        }
        if (latitudeBlank || longitudeBlank) {
            throw new CoreException(ZoneError.MISSING_LOCATION_HEADER);
        }

        double latitude = parseCoordinate(latitudeHeader);
        double longitude = parseCoordinate(longitudeHeader);

        Zone zone = required
                ? zoneService.verifyZone(latitude, longitude)
                : zoneService.findZone(latitude, longitude).orElse(null);

        if (isCurrentLocation(parameter)) {
            return new CurrentLocation(latitude, longitude, zone);
        }
        return zone;
    }

    private boolean isCurrentLocation(MethodParameter parameter) {
        return CurrentLocation.class.isAssignableFrom(parameter.getParameterType());
    }

    private double parseCoordinate(String rawValue) {
        try {
            return Double.parseDouble(rawValue.trim());
        } catch (NumberFormatException e) {
            throw new CoreException(ZoneError.INVALID_COORDINATE);
        }
    }
}
