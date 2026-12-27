package com.ecommerce.authuser.kyc.infrastructure.storage;

import com.ecommerce.authuser.kyc.exception.KycStorageUnavailableException;
import com.ecommerce.authuser.kyc.port.KycObjectStoragePort;
import io.minio.*;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

@Component
@Profile("!test")
public class MinioKycObjectStorageAdapter implements KycObjectStoragePort {
    private final MinioClient internal;
    private final MinioClient signer;
    private final String bucket;

    public MinioKycObjectStorageAdapter(MinioClient internal,
            MinioKycStorageConfiguration.KycPublicSigner signer,
            @Value("${auth.kyc-storage.bucket}") String bucket) {
        this.internal = internal;
        this.signer = signer.client();
        this.bucket = bucket;
    }

    @Override
    public PresignResult presignUpload(String key, String contentType, long size, String sha256, Duration ttl) {
        // Size and checksum are verified against the sealed object on completion.
        Instant expires = Instant.now().plusSeconds(expirySeconds(ttl));
        return new PresignResult(sign(key, Method.PUT, ttl), expires, Map.of("Content-Type", contentType));
    }

    @Override
    public DownloadResult presignDownload(String key, Duration ttl) {
        Instant expires = Instant.now().plusSeconds(expirySeconds(ttl));
        return new DownloadResult(sign(key, Method.GET, ttl), expires);
    }

    private String sign(String key, Method method, Duration ttl) {
        try {
            return signer.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(method).bucket(bucket).object(key).expiry(expirySeconds(ttl)).build());
        } catch (Exception ex) {
            throw new KycStorageUnavailableException(ex);
        }
    }

    private int expirySeconds(Duration ttl) {
        if (ttl == null || ttl.toSeconds() < 1 || ttl.toSeconds() > 604800) {
            throw new IllegalArgumentException("Invalid presign TTL");
        }
        return Math.toIntExact(ttl.toSeconds());
    }

    @Override
    public boolean copyObject(String sourceKey, String destinationKey) {
        try {
            StatObjectResponse source = internal.statObject(StatObjectArgs.builder()
                    .bucket(bucket).object(sourceKey).build());
            if (source.size() < 1 || source.size() > 10L * 1024 * 1024) return false;
            internal.copyObject(CopyObjectArgs.builder().bucket(bucket).object(destinationKey)
                    .source(CopySource.builder().bucket(bucket).object(sourceKey)
                            .matchETag(source.etag()).build()).build());
            return true;
        } catch (ErrorResponseException ex) {
            if (isMissing(ex) || (ex.errorResponse() != null
                    && "PreconditionFailed".equals(ex.errorResponse().code()))) return false;
            throw new KycStorageUnavailableException(ex);
        } catch (Exception ex) {
            throw new KycStorageUnavailableException(ex);
        }
    }

    @Override
    public Optional<ObjectMetadata> findObjectMetadata(String key) {
        try {
            // statObject performs HEAD. Hash the actual bytes because user metadata
            // supplied by a PUT client is not proof of the object checksum.
            StatObjectResponse stat = internal.statObject(StatObjectArgs.builder()
                    .bucket(bucket).object(key).build());
            if (stat.size() > 10L * 1024 * 1024) {
                return Optional.of(new ObjectMetadata(stat.size(), stat.contentType(), null));
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long count = 0;
            try (GetObjectResponse object = internal.getObject(GetObjectArgs.builder()
                    .bucket(bucket).object(key).build())) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = object.read(buffer)) != -1) {
                    count += read;
                    if (count > 10L * 1024 * 1024) {
                        return Optional.of(new ObjectMetadata(count, stat.contentType(), null));
                    }
                    digest.update(buffer, 0, read);
                }
            }
            if (count != stat.size()) throw new IllegalStateException("Object size changed");
            return Optional.of(new ObjectMetadata(stat.size(), stat.contentType(),
                    HexFormat.of().formatHex(digest.digest())));
        } catch (ErrorResponseException ex) {
            if (isMissing(ex)) return Optional.empty();
            throw new KycStorageUnavailableException(ex);
        } catch (Exception ex) {
            throw new KycStorageUnavailableException(ex);
        }
    }

    @Override
    public void deleteObject(String key) {
        try {
            internal.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (ErrorResponseException ex) {
            if (!isMissing(ex)) throw new KycStorageUnavailableException(ex);
        } catch (Exception ex) {
            throw new KycStorageUnavailableException(ex);
        }
    }

    private boolean isMissing(ErrorResponseException ex) {
        return ex.errorResponse() != null && ("NoSuchKey".equals(ex.errorResponse().code())
                || "NoSuchObject".equals(ex.errorResponse().code()));
    }
}
