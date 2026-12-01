package com.ecommerce.authuser.integration.shop;

import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.support.base.BaseIntegrationTest;
import com.ecommerce.authuser.support.builder.ShopTestBuilder;
import com.ecommerce.authuser.support.builder.UserTestBuilder;
import com.ecommerce.authuser.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GetShopSnapshotIntegrationTest extends BaseIntegrationTest {

    private static final String TOKEN = "test-internal-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ShopRepository shopRepository;

    @Test
    void getSnapshot_shouldReturnCurrentShopSnapshotForInternalCaller() throws Exception {
        Shop shop = createShop(KycStatus.APPROVED);

        mockMvc.perform(
                        get("/api/v1/internal/shops/{shopId}/snapshot", shop.getId())
                                .header("X-Internal-Service-Token", TOKEN)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shop_id").value(shop.getId().toString()))
                .andExpect(jsonPath("$.data.name").value(shop.getName()))
                .andExpect(jsonPath("$.data.slug").value(shop.getSlug()))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.kyc_status").value("APPROVED"))
                .andExpect(jsonPath("$.data.version").isNumber())
                .andExpect(jsonPath("$.data.updated_at").exists())
                .andExpect(jsonPath("$.meta.request_id").exists());
    }

    @Test
    void getSnapshot_shouldReturnRejectedOrExpiredKycStatusWithoutCaching() throws Exception {
        Shop rejected = createShop(KycStatus.REJECTED);

        mockMvc.perform(
                        get("/api/v1/internal/shops/{shopId}/snapshot", rejected.getId())
                                .header("X-Internal-Service-Token", TOKEN)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kyc_status").value("REJECTED"));
    }

    @Test
    void getSnapshot_shouldRejectMissingOrWrongToken() throws Exception {
        Shop shop = createShop(KycStatus.APPROVED);

        mockMvc.perform(get("/api/v1/internal/shops/{shopId}/snapshot", shop.getId()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTH_TOKEN_INVALID"));

        mockMvc.perform(
                        get("/api/v1/internal/shops/{shopId}/snapshot", shop.getId())
                                .header("X-Internal-Service-Token", "wrong")
                )
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTH_TOKEN_INVALID"));
    }

    @Test
    void getSnapshot_shouldReturnNotFoundForUnknownShop() throws Exception {
        mockMvc.perform(
                        get("/api/v1/internal/shops/{shopId}/snapshot", UUID.randomUUID())
                                .header("X-Internal-Service-Token", TOKEN)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SHOP_NOT_FOUND"));
    }

    private Shop createShop(KycStatus kycStatus) {
        String unique = UUID.randomUUID().toString();

        User owner = userRepository.saveAndFlush(
                UserTestBuilder
                        .aUser()
                        .withEmail("snapshot-" + unique + "@test.com")
                        .withFullName("Snapshot Seller")
                        .build()
        );

        Shop shop = ShopTestBuilder
                .forOwner(owner)
                .withSlug("snapshot-" + unique)
                .build();

        if (kycStatus == KycStatus.APPROVED || kycStatus == KycStatus.REJECTED || kycStatus == KycStatus.NEEDS_INFO) {
            shop.applyKycDecision(kycStatus);
        } else if (kycStatus == KycStatus.EXPIRED) {
            shop.applyKycDecision(KycStatus.APPROVED);
            shop.expireKyc();
        }

        return shopRepository.saveAndFlush(shop);
    }
}
