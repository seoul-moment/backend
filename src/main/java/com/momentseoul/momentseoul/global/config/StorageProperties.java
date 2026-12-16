package com.momentseoul.momentseoul.global.config;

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
        bucket = bucket.trim();
        region = region.trim();
        trustStorePath = (trustStorePath == null || trustStorePath.isBlank()) ? null : trustStorePath.trim();
    }

    private static void validateNotBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " 값은 필수입니다.");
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
