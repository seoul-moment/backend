package com.momentseoul.momentseoul.support;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.time.Duration;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;

public final class AwsEmulatorTestContainer {

    public static final String TEST_BUCKET = "moment-seoul-images";

    private static final int EMULATOR_PORT = 9297;
    private static final String CONTAINER_TRUSTSTORE_PATH = "/home/emulator/.aws/emulator/" + EMULATOR_PORT + "/truststore.p12";

    private static final GenericContainer<?> CONTAINER = new GenericContainer<>(
            DockerImageName.parse("ghcr.io/xsavikx/aws-emulator:latest")
    )
            .withExposedPorts(EMULATOR_PORT)
            .withCommand("--port", String.valueOf(EMULATOR_PORT), "--auth", "off", "--telemetry", "off")
            .waitingFor(Wait.forHealthcheck().withStartupTimeout(Duration.ofSeconds(30)));

    private static volatile Path hostTrustStorePath;
    private static volatile boolean bucketInitialized = false;

    private AwsEmulatorTestContainer() {
    }

    public static void registerProperties(DynamicPropertyRegistry registry) {
        startIfNeeded();
        String endpoint = endpoint();
        registry.add("storage.endpoint", () -> endpoint);
        registry.add("storage.public-url", () -> endpoint);
        registry.add("storage.bucket", () -> TEST_BUCKET);
        registry.add("storage.region", () -> "us-east-1");
        registry.add("storage.access-key", () -> "test");
        registry.add("storage.secret-key", () -> "test");
        registry.add("storage.trust-store-path", () -> hostTrustStorePath.toAbsolutePath().toString());
    }

    private static synchronized void startIfNeeded() {
        if (!CONTAINER.isRunning()) {
            CONTAINER.start();
        }
        if (hostTrustStorePath == null) {
            hostTrustStorePath = copyTrustStoreFromContainer();
        }
        if (!bucketInitialized) {
            createBucketIfAbsent();
            bucketInitialized = true;
        }
    }

    private static String endpoint() {
        return "https://127.0.0.1:" + CONTAINER.getMappedPort(EMULATOR_PORT);
    }

    private static Path copyTrustStoreFromContainer() {
        try {
            Path tempFile = Files.createTempFile("aws-emulator-truststore-", ".p12");
            tempFile.toFile().deleteOnExit();
            CONTAINER.copyFileFromContainer(CONTAINER_TRUSTSTORE_PATH, tempFile.toAbsolutePath().toString());
            return tempFile;
        } catch (IOException e) {
            throw new IllegalStateException("aws-emulator 컨테이너에서 truststore.p12를 복사할 수 없습니다.", e);
        }
    }

    private static void createBucketIfAbsent() {
        TrustManager[] trustManagers = loadTrustManagers(hostTrustStorePath);
        try (S3Client client = S3Client.builder()
                .endpointOverride(URI.create(endpoint()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .forcePathStyle(true)
                .httpClientBuilder(Apache5HttpClient.builder().tlsTrustManagersProvider(() -> trustManagers))
                .build()) {
            client.createBucket(CreateBucketRequest.builder().bucket(TEST_BUCKET).build());
        } catch (BucketAlreadyExistsException | BucketAlreadyOwnedByYouException ignored) {
            // 이미 생성된 버킷이면 그대로 사용한다.
        }
    }

    private static TrustManager[] loadTrustManagers(Path trustStorePath) {
        try (InputStream inputStream = Files.newInputStream(trustStorePath)) {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(inputStream, null);

            TrustManagerFactory factory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm()
            );
            factory.init(keyStore);
            return factory.getTrustManagers();
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("테스트용 TrustStore를 로드할 수 없습니다: " + trustStorePath, e);
        }
    }
}
