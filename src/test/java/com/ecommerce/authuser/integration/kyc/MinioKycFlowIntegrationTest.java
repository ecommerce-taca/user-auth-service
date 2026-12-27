package com.ecommerce.authuser.integration.kyc;

import com.ecommerce.authuser.kyc.infrastructure.storage.MinioKycObjectStorageAdapter;
import com.ecommerce.authuser.kyc.infrastructure.storage.LocalKycBucketInitializer;
import com.ecommerce.authuser.kyc.infrastructure.storage.MinioKycStorageConfiguration.KycPublicSigner;
import com.ecommerce.authuser.kyc.port.KycObjectStoragePort;
import com.ecommerce.authuser.outbox.application.OutboxPublisherService;
import com.ecommerce.authuser.outbox.infrastructure.kafka.KafkaOutboxMessageProducer;
import com.ecommerce.authuser.outbox.infrastructure.kafka.OutboxPublisherProperties;
import com.ecommerce.authuser.rbac.domain.RbacKeys;
import com.ecommerce.authuser.rbac.domain.UserRole;
import com.ecommerce.authuser.shop.domain.SellerOnboarding;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.repository.SellerOnboardingRepository;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.support.base.BaseIntegrationTest;
import com.ecommerce.authuser.support.builder.ShopTestBuilder;
import com.ecommerce.authuser.support.builder.UserTestBuilder;
import com.ecommerce.authuser.support.security.TestJwtFactory;
import com.ecommerce.authuser.user.domain.User;
import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(MinioKycFlowIntegrationTest.MinioTestConfig.class)
class MinioKycFlowIntegrationTest extends BaseIntegrationTest {
    private static final String BUCKET = "auth-private";
    private static final String ACCESS = "test-access-key";
    private static final String SECRET = "test-secret-key-123";
    private static final String BASE = "/api/v1/seller/onboarding/kyc/documents";

    @TestConfiguration(proxyBeanMethods = false)
    static class MinioTestConfig {
        @Bean(destroyMethod = "stop")
        GenericContainer<?> minio() {
            GenericContainer<?> container = new GenericContainer<>("public.ecr.aws/y9w4h2u9/minio:RELEASE.2025-09-07T16-13-09Z")
                    .withEnv("MINIO_ROOT_USER", ACCESS).withEnv("MINIO_ROOT_PASSWORD", SECRET)
                    .withCommand("server", "/data").withExposedPorts(9000)
                    .waitingFor(Wait.forHttp("/minio/health/ready").forPort(9000));
            container.start();
            return container;
        }

        @Bean
        @Primary
        KycObjectStoragePort realStorage(GenericContainer<?> minio) throws Exception {
            String endpoint = "http://" + minio.getHost() + ":" + minio.getMappedPort(9000);
            MinioClient client = MinioClient.builder().endpoint(endpoint).credentials(ACCESS, SECRET)
                    .region("us-east-1").build();
            new LocalKycBucketInitializer(client, BUCKET).run(null);
            return new MinioKycObjectStorageAdapter(client, new KycPublicSigner(client), BUCKET);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ShopRepository shops;
    @Autowired SellerOnboardingRepository onboarding;
    @Autowired KycObjectStoragePort storage;
    @Autowired OutboxPublisherService publisher;
    @Autowired OutboxPublisherProperties publisherProperties;
    @MockitoBean KafkaOutboxMessageProducer kafkaProducer;

    @Test
    void sellerUploadsAdminDownloadsAndDeletionRemovesObject() throws Exception {
        String unique = UUID.randomUUID().toString();
        User seller = userRepository.saveAndFlush(UserTestBuilder.aUser()
                .withEmail("seller-" + unique + "@test.com").build());
        Shop shop = shops.saveAndFlush(ShopTestBuilder.forOwner(seller).withSlug("kyc-" + unique).build());
        onboarding.saveAndFlush(SellerOnboarding.create(shop));
        userRoleRepository.saveAndFlush(UserRole.assign(seller,
                roleRepository.findByRoleKey(RbacKeys.Roles.SELLER).orElseThrow(), shop, seller.getId()));
        User admin = userRepository.saveAndFlush(UserTestBuilder.aUser()
                .withEmail("admin-" + unique + "@test.com").build());
        userRoleRepository.saveAndFlush(UserRole.assign(admin,
                roleRepository.findByRoleKey(RbacKeys.Roles.SUPER_ADMIN).orElseThrow(), null, admin.getId()));
        String sellerAuth = "Bearer " + TestJwtFactory.createUserToken(seller.getId(), List.of(RbacKeys.Roles.SELLER)).value();
        String adminAuth = "Bearer " + TestJwtFactory.createUserToken(admin.getId(), List.of(RbacKeys.Roles.SUPER_ADMIN)).value();
        byte[] bytes = "%PDF-1.4\nKYC test document".getBytes(StandardCharsets.UTF_8);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        String presignBody = json.writeValueAsString(java.util.Map.of("document_type", "BUSINESS_REGISTRATION",
                "file_name", "registration.pdf", "content_type", "application/pdf",
                "size_bytes", bytes.length, "sha256", hash));
        String response = mvc.perform(post(BASE + "/presign").header("Authorization", sellerAuth)
                        .contentType("application/json").content(presignBody))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var data = json.readTree(response).path("data");
        String id = data.path("document_id").asText();
        String key = data.path("object_key").asText();
        String uploadUrl = data.path("upload_url").asText();
        String complete = json.writeValueAsString(java.util.Map.of("document_id", id, "object_key", key,
                "size_bytes", bytes.length, "content_type", "application/pdf", "sha256", hash));
        mvc.perform(post(BASE + "/complete").header("Authorization", sellerAuth)
                .contentType("application/json").content(complete)).andExpect(status().isBadRequest());

        HttpClient http = HttpClient.newHttpClient();
        assertThat(put(http, uploadUrl, new byte[]{1})).isBetween(200, 299);
        mvc.perform(post(BASE + "/complete").header("Authorization", sellerAuth)
                .contentType("application/json").content(complete)).andExpect(status().isBadRequest());
        byte[] wrongHash = bytes.clone();
        wrongHash[0] ^= 1;
        assertThat(put(http, uploadUrl, wrongHash)).isBetween(200, 299);
        mvc.perform(post(BASE + "/complete").header("Authorization", sellerAuth)
                .contentType("application/json").content(complete)).andExpect(status().isBadRequest());
        assertThat(http.send(HttpRequest.newBuilder(URI.create(uploadUrl)).header("Content-Type", "image/png")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode()).isBetween(200, 299);
        mvc.perform(post(BASE + "/complete").header("Authorization", sellerAuth)
                .contentType("application/json").content(complete)).andExpect(status().isBadRequest());
        assertThat(put(http, uploadUrl, bytes)).isBetween(200, 299);
        mvc.perform(post(BASE + "/complete").header("Authorization", sellerAuth)
                .contentType("application/json").content(complete))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("UPLOADED"));
        // Reusing the PUT URL must not alter the document served to the admin.
        assertThat(put(http, uploadUrl, "replacement".getBytes(StandardCharsets.UTF_8))).isBetween(200, 299);
        String detail = mvc.perform(get("/api/v1/admin/shops/" + shop.getId() + "/kyc")
                        .header("Authorization", adminAuth)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String downloadUrl = json.readTree(detail).path("data").path("kyc_case")
                .path("documents").get(0).path("download_url").asText();
        var get = HttpRequest.newBuilder(URI.create(downloadUrl)).GET().build();
        assertThat(http.send(get, HttpResponse.BodyHandlers.ofByteArray()).body()).isEqualTo(bytes);
        mvc.perform(delete(BASE + "/" + id).header("Authorization", sellerAuth))
                .andExpect(status().isNoContent());
        publisherProperties.setEnabled(true);
        try {
            assertThat(publisher.publishPendingBatch()).isGreaterThanOrEqualTo(2);
        } finally {
            publisherProperties.setEnabled(false);
        }
        assertThat(http.send(get, HttpResponse.BodyHandlers.ofByteArray()).statusCode()).isEqualTo(404);
        assertThat(storage.findObjectMetadata(key)).isEmpty();
    }

    private int put(HttpClient http, String url, byte[] bytes) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/pdf")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
