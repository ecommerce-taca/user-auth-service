package com.ecommerce.authuser.kyc.infrastructure.storage;

import com.ecommerce.authuser.common.id.UuidV7Generator;
import com.ecommerce.authuser.kyc.port.KycObjectStoragePort;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Profile("test")
public class MockKycObjectStorageAdapter implements KycObjectStoragePort {

    private final Map<String, ObjectMetadata> objects = new ConcurrentHashMap<>();

    @Override
    public boolean copyObject(String sourceKey, String destinationKey) {
        ObjectMetadata metadata = objects.get(sourceKey);
        if (metadata == null) {
            return false;
        }
        objects.put(destinationKey, metadata);
        return true;
    }

    @Override
    public void deleteObject(String objectKey) {
        objects.remove(objectKey);
    }

    @Override
    public PresignResult presignUpload(
            String objectKey,
            String contentType,
            long sizeBytes,
            String sha256,
            Duration ttl
    ) {

        Instant expiresAt = Instant.now().plus(ttl);

        String uploadUrl =
                "https://storage.example/mock-upload/"
                        + UuidV7Generator.generate();

        objects.put(
                objectKey,
                new ObjectMetadata(
                        sizeBytes,
                        contentType,
                        sha256
                )
        );

        return new PresignResult(
                uploadUrl,
                expiresAt,
                Map.of(
                        "Content-Type",
                        contentType,
                        "x-content-sha256",
                        sha256
                )
        );
    }

    @Override
    public Optional<ObjectMetadata> findObjectMetadata(String objectKey) {
        if (objectKey == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(
                objects.get(objectKey)
        );
    }

    @Override
    public DownloadResult presignDownload(
            String objectKey,
            Duration ttl
    ) {

        if (objectKey == null || objectKey.isBlank()) {
            throw new IllegalArgumentException(
                    "objectKey must not be blank"
            );
        }

        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException(
                    "ttl must be positive"
            );
        }

        Instant expiresAt = Instant.now().plus(ttl);

        String downloadUrl =
                "https://storage.example/mock-download/"
                        + UuidV7Generator.generate();

        return new DownloadResult(
                downloadUrl,
                expiresAt
        );
    }
}
