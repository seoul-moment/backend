package com.momentseoul.momentseoul.global.config;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeletePublicAccessBlockRequest;
import software.amazon.awssdk.services.s3.model.PutBucketPolicyRequest;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class S3Config {

    private final StorageProperties storageProperties;

    @Bean
    public S3Client s3Client() {
        AwsBasicCredentials credentials = AwsBasicCredentials.create(
                storageProperties.accessKey(),
                storageProperties.secretKey()
        );

        S3ClientBuilder builder = S3Client.builder()
                .endpointOverride(URI.create(storageProperties.endpoint()))
                .region(Region.of(storageProperties.region()))
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .forcePathStyle(true);

        applyCustomTrustStoreIfPresent(builder);
        return builder.build();
    }

    // 로컬에서 앱 기동 시 버킷 및 공개 읽기 정책을 자동 구성 (운영에서는 미사용)
    @Bean
    @Profile("dev")
    public ApplicationRunner localS3BucketInitializer(S3Client s3Client) {
        return args -> {
            String trustStorePath = storageProperties.trustStorePath();
            if (trustStorePath != null && !Files.isRegularFile(Path.of(trustStorePath))) {
                return;
            }

            String bucket = storageProperties.bucket();
            try {
                try {
                    s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                    log.info("로컬 S3 버킷이 자동 생성되었습니다: {}", bucket);
                } catch (BucketAlreadyExistsException | BucketAlreadyOwnedByYouException e) {
                    log.debug("로컬 S3 버킷이 이미 존재합니다: {}", bucket);
                }

                s3Client.deletePublicAccessBlock(DeletePublicAccessBlockRequest.builder().bucket(bucket).build());
                String publicReadPolicy = """
                        {
                          "Version": "2012-10-17",
                          "Statement": [
                            {
                              "Effect": "Allow",
                              "Principal": "*",
                              "Action": "s3:GetObject",
                              "Resource": "arn:aws:s3:::%s/*"
                            }
                          ]
                        }
                        """.formatted(bucket);
                s3Client.putBucketPolicy(PutBucketPolicyRequest.builder()
                        .bucket(bucket)
                        .policy(publicReadPolicy)
                        .build());
                log.info("로컬 S3 버킷 공개 읽기 정책이 적용되었습니다: {}", bucket);
            } catch (Exception e) {
                log.warn("로컬 S3 버킷 자동 초기화를 건너뜁니다 (bucket={}): {}", bucket, e.getMessage());
            }
        };
    }

    // 로컬 aws-emulator의 자체 서명 HTTPS 인증서를 S3Client 전용으로 신뢰하기 위한 설정 (운영에서는 미사용)
    private void applyCustomTrustStoreIfPresent(S3ClientBuilder builder) {
        String trustStorePath = storageProperties.trustStorePath();
        if (trustStorePath == null) {
            return;
        }

        Path path = Path.of(trustStorePath);
        if (!Files.isRegularFile(path)) {
            log.warn("S3 커스텀 TrustStore 파일을 찾을 수 없어 기본 JVM TrustStore를 사용합니다: {}", path);
            return;
        }

        TrustManager[] trustManagers = loadPkcs12TrustManagers(path);
        builder.httpClientBuilder(
                Apache5HttpClient.builder().tlsTrustManagersProvider(() -> trustManagers)
        );
    }

    private TrustManager[] loadPkcs12TrustManagers(Path path) {
        try (InputStream inputStream = Files.newInputStream(path)) {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(inputStream, null);

            TrustManagerFactory factory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm()
            );
            factory.init(keyStore);
            return factory.getTrustManagers();
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("S3 커스텀 TrustStore를 로드할 수 없습니다: " + path, e);
        }
    }
}
