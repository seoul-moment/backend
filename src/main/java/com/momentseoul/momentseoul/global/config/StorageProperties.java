package com.momentseoul.momentseoul.global.config;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("storage")
public record StorageProperties(
        String endpoint,
        String publicUrl,
        String bucket,
        String region,
        String accessKey,
        String secretKey,
        String trustStorePath
) {

    public StorageProperties {
        validateNotBlank(endpoint, "storage.endpoint");
        validateNotBlank(publicUrl, "storage.public-url");
        validateNotBlank(bucket, "storage.bucket");
        validateNotBlank(region, "storage.region");
        validateNotBlank(accessKey, "storage.access-key");
        validateNotBlank(secretKey, "storage.secret-key");

        endpoint = stripTrailingSlashes(endpoint.trim());
        publicUrl = stripTrailingSlashes(publicUrl.trim());
        validateHttpUrl(endpoint, "storage.endpoint");
        validateHttpUrl(publicUrl, "storage.public-url");

        bucket = bucket.trim();
        region = region.trim();
        trustStorePath = (trustStorePath == null || trustStorePath.isBlank()) ? null : trustStorePath.trim();
    }

    private static void validateNotBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " 값은 필수입니다.");
        }
    }

    private static void validateHttpUrl(String value, String fieldName) {
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(fieldName + " 값이 올바른 URL 형식이 아닙니다: " + value, e);
        }

        String scheme = uri.getScheme();
        if (scheme == null
                || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null) {
            throw new IllegalArgumentException(fieldName + " 값은 http 또는 https URL이어야 합니다: " + value);
        }
    }

    private static String stripTrailingSlashes(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }
}
