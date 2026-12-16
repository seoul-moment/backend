package com.momentseoul.momentseoul.image.domain;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ImageFormat {

    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp");

    private final String extension;
    private final String contentType;

    public static ImageFormat detect(byte[] header) {
        if (header == null) {
            throw new CoreException(ImageError.UNSUPPORTED_FORMAT);
        }
        if (isJpeg(header)) {
            return JPEG;
        }
        if (isPng(header)) {
            return PNG;
        }
        if (isWebp(header)) {
            return WEBP;
        }
        throw new CoreException(ImageError.UNSUPPORTED_FORMAT);
    }

    private static boolean isJpeg(byte[] header) {
        return header.length >= 3
                && header[0] == (byte) 0xFF
                && header[1] == (byte) 0xD8
                && header[2] == (byte) 0xFF;
    }

    private static boolean isPng(byte[] header) {
        return header.length >= 8
                && header[0] == (byte) 0x89
                && header[1] == 0x50
                && header[2] == 0x4E
                && header[3] == 0x47
                && header[4] == 0x0D
                && header[5] == 0x0A
                && header[6] == 0x1A
                && header[7] == 0x0A;
    }

    private static boolean isWebp(byte[] header) {
        return header.length >= 12
                && header[0] == 0x52
                && header[1] == 0x49
                && header[2] == 0x46
                && header[3] == 0x46
                && header[8] == 0x57
                && header[9] == 0x45
                && header[10] == 0x42
                && header[11] == 0x50;
    }
}
