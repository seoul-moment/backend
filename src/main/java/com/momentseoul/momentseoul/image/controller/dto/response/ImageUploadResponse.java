package com.momentseoul.momentseoul.image.controller.dto.response;

public record ImageUploadResponse(
        String imageUrl
) {

    public static ImageUploadResponse of(String imageUrl) {
        return new ImageUploadResponse(imageUrl);
    }
}
