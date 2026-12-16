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
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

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
