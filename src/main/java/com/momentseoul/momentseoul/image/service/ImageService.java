package com.momentseoul.momentseoul.image.service;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.domain.ImageFormat;
import com.momentseoul.momentseoul.image.exception.ImageError;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImageService {

    private final StorageProperties storageProperties;
    private final S3Client s3Client;

    public String uploadImage(MultipartFile file) {
        validateFile(file);
        ImageFormat format = detectFormat(file);
        String key = UUID.randomUUID() + "." + format.getExtension();

        try (InputStream inputStream = file.getInputStream()) {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(storageProperties.bucket())
                    .key(key)
                    .contentType(format.getContentType())
                    .contentLength(file.getSize())
                    .build();

            s3Client.putObject(putObjectRequest, RequestBody.fromInputStream(inputStream, file.getSize()));
            return storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/" + key;
        } catch (Exception e) {
            log.error("이미지 업로드 실패 - key: {}, bucket: {}, error: {}", key, storageProperties.bucket(), e.getMessage(), e);
            throw new CoreException(ImageError.UPLOAD_FAILED);
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new CoreException(ImageError.EMPTY_FILE);
        }
        if (file.getSize() > 10L * 1024 * 1024) {
            throw new CoreException(ImageError.FILE_SIZE_EXCEEDED);
        }
    }

    private ImageFormat detectFormat(MultipartFile file) {
        try (InputStream inputStream = file.getInputStream()) {
            byte[] header = inputStream.readNBytes(12);
            return ImageFormat.detect(header);
        } catch (IOException e) {
            log.error("이미지 파일 읽기 실패 - error: {}", e.getMessage(), e);
            throw new CoreException(ImageError.UPLOAD_FAILED);
        }
    }
}
