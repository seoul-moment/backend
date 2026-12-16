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
        return parameter.hasParameterAnnotation(CurrentZone.class)
                && Zone.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory
    ) {
        String latitudeHeader = webRequest.getHeader("X-Latitude");
        String longitudeHeader = webRequest.getHeader("X-Longitude");

        if (latitudeHeader == null || latitudeHeader.isBlank()
                || longitudeHeader == null || longitudeHeader.isBlank()) {
            throw new CoreException(ZoneError.MISSING_LOCATION_HEADER);
        }

        double latitude = parseCoordinate(latitudeHeader);
        double longitude = parseCoordinate(longitudeHeader);

        CurrentZone annotation = parameter.getParameterAnnotation(CurrentZone.class);
        boolean required = annotation == null || annotation.required();

        if (required) {
            return zoneService.verifyZone(latitude, longitude);
        }
        return zoneService.findZone(latitude, longitude).orElse(null);
    }

    private double parseCoordinate(String rawValue) {
        try {
            return Double.parseDouble(rawValue.trim());
        } catch (NumberFormatException e) {
            throw new CoreException(ZoneError.INVALID_COORDINATE);
        }
    }
}
