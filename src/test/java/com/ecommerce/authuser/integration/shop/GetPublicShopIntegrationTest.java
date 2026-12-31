package com.ecommerce.authuser.integration.shop;

import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.support.base.BaseIntegrationTest;
import com.ecommerce.authuser.support.builder.ShopTestBuilder;
import com.ecommerce.authuser.support.builder.UserTestBuilder;
import com.ecommerce.authuser.support.security.TestJwtFactory;
import com.ecommerce.authuser.support.security.TestUserToken;
import com.ecommerce.authuser.user.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GetPublicShopIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ShopRepository shopRepository;

    @Test
    void getPublicShop_shouldReturnIsFollowingAccuratePerActorAndGuestAndPreventIdor() throws Exception {
        String suffix = UUID.randomUUID().toString();
        User owner = createUser("owner-" + suffix + "@test.com", "Owner");
        User buyerA = createUser("buyer-a-" + suffix + "@test.com", "Buyer A");
        User buyerB = createUser("buyer-b-" + suffix + "@test.com", "Buyer B");

        Shop shop = shopRepository.saveAndFlush(
                ShopTestBuilder.forOwner(owner)
                        .withName("Follow Detail Shop")
                        .withSlug("follow-detail-" + suffix)
                        .withDescription("Shop for testing is_following")
                        .build()
        );

        TestUserToken tokenA = TestJwtFactory.createUserToken(buyerA.getId(), List.of("BUYER"));
        TestUserToken tokenB = TestJwtFactory.createUserToken(buyerB.getId(), List.of("BUYER"));

        // Guest sees is_following=false and all existing fields intact
        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(shop.getId().toString()))
                .andExpect(jsonPath("$.data.name").value("Follow Detail Shop"))
                .andExpect(jsonPath("$.data.slug").value(shop.getSlug()))
                .andExpect(jsonPath("$.data.description").value("Shop for testing is_following"))
                .andExpect(jsonPath("$.data.is_verified").exists())
                .andExpect(jsonPath("$.data.status").value(shop.getStatus().name()))
                .andExpect(jsonPath("$.data.follower_count").value(0))
                .andExpect(jsonPath("$.data.is_following").value(false))
                .andExpect(jsonPath("$.data.created_at").exists())
                .andExpect(jsonPath("$.meta.request_id").isNotEmpty());

        // Buyer A before following -> false
        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(0))
                .andExpect(jsonPath("$.data.is_following").value(false));

        // Buyer A follows the shop
        mockMvc.perform(post("/api/v1/shops/{shopId}/follow", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isCreated());

        // Buyer A sees true (both by UUID and by slug)
        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(1))
                .andExpect(jsonPath("$.data.is_following").value(true));

        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getSlug())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(1))
                .andExpect(jsonPath("$.data.is_following").value(true));

        // Buyer B (not following) still sees false even if passing user_id of Buyer A (IDOR prevention)
        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenB.value())
                        .queryParam("user_id", buyerA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(1))
                .andExpect(jsonPath("$.data.is_following").value(false));

        // Guest passing user_id of Buyer A still sees false (IDOR prevention)
        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .queryParam("user_id", buyerA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(1))
                .andExpect(jsonPath("$.data.is_following").value(false));

        // Buyer B also follows the shop -> both see true, follower_count=2
        mockMvc.perform(post("/api/v1/shops/{shopId}/follow", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenB.value()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(2))
                .andExpect(jsonPath("$.data.is_following").value(true));

        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenB.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(2))
                .andExpect(jsonPath("$.data.is_following").value(true));

        // Buyer A unfollows -> Buyer A sees false, Buyer B still sees true, follower_count=1
        mockMvc.perform(delete("/api/v1/shops/{shopId}/follow", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenA.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(1))
                .andExpect(jsonPath("$.data.is_following").value(false));

        mockMvc.perform(get("/api/v1/shops/{shopId}", shop.getId().toString())
                        .header("Authorization", "Bearer " + tokenB.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.follower_count").value(1))
                .andExpect(jsonPath("$.data.is_following").value(true));
    }

    @Test
    void getPublicShop_nonExistentShop_shouldReturn404EvenWhenAuthenticated() throws Exception {
        String suffix = UUID.randomUUID().toString();
        User buyer = createUser("buyer-404-" + suffix + "@test.com", "Buyer 404");
        TestUserToken token = TestJwtFactory.createUserToken(buyer.getId(), List.of("BUYER"));

        mockMvc.perform(get("/api/v1/shops/{shopId}", UUID.randomUUID().toString())
                        .header("Authorization", "Bearer " + token.value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SHOP_NOT_FOUND"));
    }

    private User createUser(String email, String fullName) {
        return userRepository.saveAndFlush(
                UserTestBuilder.aUser()
                        .withEmail(email)
                        .withEmailNormalized(email)
                        .withFullName(fullName)
                        .build()
        );
    }
}
