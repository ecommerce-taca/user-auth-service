package com.ecommerce.authuser.kyc.infrastructure.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetBucketLifecycleArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.SetBucketLifecycleArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.messages.Expiration;
import io.minio.messages.LifecycleConfiguration;
import io.minio.messages.LifecycleRule;
import io.minio.messages.RuleFilter;
import io.minio.messages.Status;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
@Profile("local")
@ConditionalOnProperty(name = "auth.kyc-storage.initialize-local-bucket", havingValue = "true")
public class LocalKycBucketInitializer implements ApplicationRunner {
    private final MinioClient client;
    private final String bucket;

    public LocalKycBucketInitializer(MinioClient client, @Value("${auth.kyc-storage.bucket}") String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        // Compose starts MinIO before the application, but the server may still be starting.
        boolean exists = false;
        Exception last = null;
        for (int attempt = 0; attempt < 30; attempt++) {
            try {
                exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                last = null;
                break;
            } catch (Exception ex) {
                last = ex;
                Thread.sleep(2000);
            }
        }
        if (last != null) throw last;
        if (!exists) client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());

        var rules = new ArrayList<LifecycleRule>();
        try {
            LifecycleConfiguration existing = client.getBucketLifecycle(
                    GetBucketLifecycleArgs.builder().bucket(bucket).build());
            if (existing != null && existing.rules() != null) rules.addAll(existing.rules());
        } catch (ErrorResponseException ex) {
            if (ex.errorResponse() == null || !"NoSuchLifecycleConfiguration".equals(ex.errorResponse().code())) throw ex;
        }
        if (rules.stream().noneMatch(rule -> "kyc-staging-expiry".equals(rule.id()))) {
            rules.add(new LifecycleRule(Status.ENABLED, null,
                    new Expiration((java.time.ZonedDateTime) null, 1, null),
                    new RuleFilter("private/kyc/"), "kyc-staging-expiry", null, null, null));
            client.setBucketLifecycle(SetBucketLifecycleArgs.builder().bucket(bucket)
                    .config(new LifecycleConfiguration(rules)).build());
        }
    }
}
