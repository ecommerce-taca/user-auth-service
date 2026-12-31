package com.ecommerce.authuser.shop.web.publicprofile;

import com.ecommerce.authuser.common.web.GlobalExceptionHandler;
import com.ecommerce.authuser.shop.application.publicprofile.GetPublicShopQuery;
import com.ecommerce.authuser.shop.application.publicprofile.GetPublicShopResult;
import com.ecommerce.authuser.shop.application.publicprofile.GetPublicShopService;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.ecommerce.authuser.shop.exception.ShopNotFoundException;
import com.ecommerce.authuser.shop.port.ShopAssetUrlPort;
import com.ecommerce.authuser.shopfollow.application.count.GetFollowerCountService;
import com.ecommerce.authuser.shopfollow.web.count.GetFollowerCountController;

import org.junit.jupiter.api.Test;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GetPublicShopControllerTest {

    private final GetPublicShopService getPublicShopService = mock(GetPublicShopService.class);
    private final ShopAssetUrlPort shopAssetUrlPort = mock(ShopAssetUrlPort.class);
    private final GetFollowerCountService getFollowerCountService = mock(GetFollowerCountService.class);

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(
                    new GetPublicShopController(getPublicShopService, shopAssetUrlPort),
                    new GetFollowerCountController(getFollowerCountService)
            )
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID shopId = UUID.fromString("01912f31-7a1b-7c12-9c55-8b1c34a6d921");

    @Test
    void getPublicShop_shouldReturn200ForCanonicalUuid() throws Exception {
        when(getPublicShopService.get(GetPublicShopQuery.byId(shopId))).thenReturn(sampleResult(false));
        when(shopAssetUrlPort.resolveLogoUrl("shops/logo.png")).thenReturn("https://cdn.example/logo.png");

        mockMvc.perform(get("/api/v1/shops/{shopId}", shopId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(shopId.toString()))
                .andExpect(jsonPath("$.data.slug").value("tgdd-vip-mvp-1"))
                .andExpect(jsonPath("$.data.name").value("TGDD VIP"))
                .andExpect(jsonPath("$.data.logo_url").value("https://cdn.example/logo.png"))
                .andExpect(jsonPath("$.data.is_verified").value(true))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.follower_count").value(120))
                .andExpect(jsonPath("$.data.is_following").value(false))
                .andExpect(jsonPath("$.meta.request_id").exists());
    }

    @Test
    void getPublicShop_shouldReturn200ForValidSlug() throws Exception {
        when(getPublicShopService.get(GetPublicShopQuery.bySlug("tgdd-vip-mvp-1"))).thenReturn(sampleResult(false));
        when(shopAssetUrlPort.resolveLogoUrl("shops/logo.png")).thenReturn("https://cdn.example/logo.png");

        mockMvc.perform(get("/api/v1/shops/{shopId}", "tgdd-vip-mvp-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(shopId.toString()))
                .andExpect(jsonPath("$.data.slug").value("tgdd-vip-mvp-1"))
                .andExpect(jsonPath("$.data.is_following").value(false))
                .andExpect(jsonPath("$.meta.request_id").exists());
    }

    @Test
    void getPublicShop_guestShouldIgnoreUserIdQueryParam() throws Exception {
        UUID victimUserId = UUID.fromString("01912f31-7a1b-7c12-9c55-8b1c34a6d999");
        when(getPublicShopService.get(GetPublicShopQuery.byId(shopId, null))).thenReturn(sampleResult(false));
        when(shopAssetUrlPort.resolveLogoUrl("shops/logo.png")).thenReturn("https://cdn.example/logo.png");

        mockMvc.perform(get("/api/v1/shops/{shopId}", shopId.toString())
                        .queryParam("user_id", victimUserId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.is_following").value(false));
    }

    @Test
    void getPublicShop_shouldReturn404WhenUuidNotFound() throws Exception {
        when(getPublicShopService.get(GetPublicShopQuery.byId(shopId))).thenThrow(new ShopNotFoundException());

        mockMvc.perform(get("/api/v1/shops/{shopId}", shopId.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SHOP_NOT_FOUND"));
    }

    @Test
    void getPublicShop_shouldReturn404WhenSlugNotFoundOrDeleted() throws Exception {
        when(getPublicShopService.get(GetPublicShopQuery.bySlug("deleted-shop"))).thenThrow(new ShopNotFoundException());

        mockMvc.perform(get("/api/v1/shops/{shopId}", "deleted-shop"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SHOP_NOT_FOUND"));
    }

    @Test
    void getPublicShop_shouldReturn400AuthInvalidInputForMalformedSlug() throws Exception {
        mockMvc.perform(get("/api/v1/shops/{shopId}", "ab"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("AUTH_INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value("Thông tin shop chưa đúng."));

        mockMvc.perform(get("/api/v1/shops/{shopId}", "invalid_slug!"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("AUTH_INVALID_INPUT"));

        verifyNoInteractions(getPublicShopService);
    }

    @Test
    void getFollowerCount_shouldStillRejectSlugWith400AuthInvalidInput() throws Exception {
        mockMvc.perform(get("/api/v1/shops/{shopId}/followers/count", "tgdd-vip-mvp-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("AUTH_INVALID_INPUT"));

        verifyNoInteractions(getFollowerCountService);
    }

    private GetPublicShopResult sampleResult(boolean following) {
        return new GetPublicShopResult(
                shopId,
                "TGDD VIP",
                "tgdd-vip-mvp-1",
                "shops/logo.png",
                "Flagship store",
                true,
                ShopStatus.ACTIVE,
                120L,
                following,
                Instant.parse("2026-08-01T09:00:00Z")
        );
    }
}
