package com.momentseoul.momentseoul.global.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("cors")
public record CorsProperties(
        List<String> allowedOrigins,
        List<String> allowedMethods,
        List<String> allowedHeaders
) {

    public CorsProperties {
        allowedOrigins = normalize(allowedOrigins);
        allowedMethods = normalize(allowedMethods);
        allowedHeaders = normalize(allowedHeaders);
    }

    private static List<String> normalize(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(String::trim)
                .filter(v -> !v.isEmpty())
                .toList();
    }
}
