package com.ecommerce.authuser.kyc.infrastructure.storage;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!test")
public class MinioKycStorageConfiguration {

    @Bean
    MinioClient kycInternalMinioClient(
            @Value("${auth.kyc-storage.internal-endpoint}") String endpoint,
            @Value("${auth.kyc-storage.access-key}") String accessKey,
            @Value("${auth.kyc-storage.secret-key}") String secretKey,
            @Value("${auth.kyc-storage.region}") String region) {
        return MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).region(region).build();
    }

    @Bean
    KycPublicSigner kycPublicSigner(
            @Value("${auth.kyc-storage.public-endpoint}") String endpoint,
            @Value("${auth.kyc-storage.access-key}") String accessKey,
            @Value("${auth.kyc-storage.secret-key}") String secretKey,
            @Value("${auth.kyc-storage.region}") String region) {
        // Sign the browser-facing host directly. Rewriting a signed URL breaks SigV4.
        return new KycPublicSigner(MinioClient.builder().endpoint(endpoint)
                .credentials(accessKey, secretKey).region(region).build());
    }

    public record KycPublicSigner(MinioClient client) {}
}
