package com.momentseoul.momentseoul.image.util;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ImageUrlValidator {

    private final StorageProperties storageProperties;

    public void validate(String imageUrl) {
        if (!isValid(imageUrl)) {
            throw new CoreException(ImageError.INVALID_IMAGE_URL);
        }
    }

    public boolean isValid(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return false;
        }

        URI uri = parseUri(imageUrl);
        if (uri == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return false;
        }

        URI expectedBase = URI.create(storageProperties.publicUrl());
        if (!matchesOrigin(uri, expectedBase)) {
            return false;
        }

        String rawPath = uri.getRawPath();
        String expectedPrefix = normalizeBasePath(expectedBase.getRawPath()) + "/" + storageProperties.bucket() + "/";
        if (rawPath == null || !rawPath.startsWith(expectedPrefix)) {
            return false;
        }

        String fileName = rawPath.substring(expectedPrefix.length());
        return fileName.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.(jpg|png|webp)$");
    }

    private URI parseUri(String value) {
        try {
            return URI.create(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean matchesOrigin(URI actual, URI expected) {
        if (actual.getScheme() == null || actual.getHost() == null) {
            return false;
        }
        return actual.getScheme().equalsIgnoreCase(expected.getScheme())
                && actual.getHost().equalsIgnoreCase(expected.getHost())
                && actual.getPort() == expected.getPort();
    }

    private String normalizeBasePath(String basePath) {
        if (basePath == null || basePath.equals("/")) {
            return "";
        }
        return basePath;
    }
}
