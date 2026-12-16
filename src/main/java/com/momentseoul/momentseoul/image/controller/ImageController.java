package com.momentseoul.momentseoul.image.controller;

import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.image.ImageControllerDoc;
import com.momentseoul.momentseoul.image.controller.dto.response.ImageUploadResponse;
import com.momentseoul.momentseoul.image.service.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/images")
@RequiredArgsConstructor
public class ImageController implements ImageControllerDoc {

    private final ImageService imageService;

    @Override
    @PostMapping(
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ApiResponse<ImageUploadResponse> uploadImage(@RequestPart("file") MultipartFile file) {
        String imageUrl = imageService.uploadImage(file);
        return ApiResponse.success(ImageUploadResponse.of(imageUrl));
    }
}
