package com.ecommerce.authuser.shop.application.publicprofile;

import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.ecommerce.authuser.shop.exception.InvalidPublicShopQueryException;
import com.ecommerce.authuser.shop.exception.ShopNotFoundException;
import com.ecommerce.authuser.shop.port.ShopFollowerCountPort;
import com.ecommerce.authuser.shop.repository.ShopRepository;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GetPublicShopServiceTest {

    private final ShopRepository shopRepository = mock(ShopRepository.class);
    private final ShopFollowerCountPort shopFollowerCountPort = mock(ShopFollowerCountPort.class);

    private final GetPublicShopService service =
            new GetPublicShopService(shopRepository, shopFollowerCountPort);

    private final UUID shopId = UUID.fromString("01912f31-7a1b-7c12-9c55-8b1c34a6d921");

    @Test
    void get_shouldLookupByUuidWhenShopIdProvided() {
        Shop shop = activeShop(shopId, "tgdd-vip-mvp-1");
        when(shopRepository.findByIdAndDeletedAtIsNull(shopId)).thenReturn(Optional.of(shop));
        when(shopFollowerCountPort.countFollowers(shopId)).thenReturn(42L);

        GetPublicShopResult result = service.get(GetPublicShopQuery.byId(shopId));

        assertEquals(shopId, result.shopId());
        assertEquals("tgdd-vip-mvp-1", result.slug());
        assertEquals(42L, result.followerCount());
        assertTrue(result.verified());
        assertFalse(result.following());
        verify(shopRepository).findByIdAndDeletedAtIsNull(shopId);
        verify(shopFollowerCountPort, never()).isFollowing(any(), any());
    }

    @Test
    void get_shouldReturnFollowingTrueWhenActorFollowsShop() {
        UUID actorId = UUID.fromString("01912f31-7a1b-7c12-9c55-8b1c34a6d999");
        Shop shop = activeShop(shopId, "tgdd-vip-mvp-1");
        when(shopRepository.findByIdAndDeletedAtIsNull(shopId)).thenReturn(Optional.of(shop));
        when(shopFollowerCountPort.countFollowers(shopId)).thenReturn(42L);
        when(shopFollowerCountPort.isFollowing(shopId, actorId)).thenReturn(true);

        GetPublicShopResult result = service.get(GetPublicShopQuery.byId(shopId, actorId));

        assertTrue(result.following());
        assertEquals(42L, result.followerCount());
        verify(shopFollowerCountPort).isFollowing(shopId, actorId);
    }

    @Test
    void get_shouldReturnFollowingFalseWhenActorDoesNotFollowShop() {
        UUID actorId = UUID.fromString("01912f31-7a1b-7c12-9c55-8b1c34a6d998");
        Shop shop = activeShop(shopId, "tgdd-vip-mvp-1");
        when(shopRepository.findBySlugAndDeletedAtIsNull("tgdd-vip-mvp-1")).thenReturn(Optional.of(shop));
        when(shopFollowerCountPort.countFollowers(shopId)).thenReturn(42L);
        when(shopFollowerCountPort.isFollowing(shopId, actorId)).thenReturn(false);

        GetPublicShopResult result = service.get(GetPublicShopQuery.bySlug("tgdd-vip-mvp-1", actorId));

        assertFalse(result.following());
        verify(shopFollowerCountPort).isFollowing(shopId, actorId);
    }

    @Test
    void get_shouldLookupBySlugWhenSlugProvided() {
        Shop shop = activeShop(shopId, "tgdd-vip-mvp-1");
        when(shopRepository.findBySlugAndDeletedAtIsNull("tgdd-vip-mvp-1")).thenReturn(Optional.of(shop));
        when(shopFollowerCountPort.countFollowers(shopId)).thenReturn(15L);

        GetPublicShopResult result = service.get(GetPublicShopQuery.bySlug("tgdd-vip-mvp-1"));

        assertEquals(shopId, result.shopId());
        assertEquals("tgdd-vip-mvp-1", result.slug());
        assertEquals(15L, result.followerCount());
        assertFalse(result.following());
        verify(shopRepository).findBySlugAndDeletedAtIsNull("tgdd-vip-mvp-1");
        verify(shopFollowerCountPort, never()).isFollowing(any(), any());
    }

    @Test
    void get_shouldThrowNotFoundWhenUuidDoesNotExist() {
        when(shopRepository.findByIdAndDeletedAtIsNull(shopId)).thenReturn(Optional.empty());

        assertThrows(ShopNotFoundException.class, () -> service.get(GetPublicShopQuery.byId(shopId)));
        verifyNoInteractions(shopFollowerCountPort);
    }

    @Test
    void get_shouldThrowNotFoundWhenSlugDoesNotExist() {
        when(shopRepository.findBySlugAndDeletedAtIsNull("missing-shop")).thenReturn(Optional.empty());

        assertThrows(ShopNotFoundException.class, () -> service.get(GetPublicShopQuery.bySlug("missing-shop")));
        verifyNoInteractions(shopFollowerCountPort);
    }

    @Test
    void get_shouldThrowNotFoundWhenShopStatusIsDeleted() {
        Shop deletedShop = mock(Shop.class);
        when(deletedShop.getStatus()).thenReturn(ShopStatus.DELETED);
        when(shopRepository.findBySlugAndDeletedAtIsNull("deleted-shop")).thenReturn(Optional.of(deletedShop));

        assertThrows(ShopNotFoundException.class, () -> service.get(GetPublicShopQuery.bySlug("deleted-shop")));
        verifyNoInteractions(shopFollowerCountPort);
    }

    @Test
    void get_shouldThrowInvalidQueryWhenBothIdAndSlugMissing() {
        assertThrows(InvalidPublicShopQueryException.class, () -> service.get(new GetPublicShopQuery(null, "  ")));
        assertThrows(InvalidPublicShopQueryException.class, () -> service.get(null));
    }

    private Shop activeShop(UUID id, String slug) {
        Shop shop = mock(Shop.class);
        when(shop.getId()).thenReturn(id);
        when(shop.getName()).thenReturn("TGDD VIP");
        when(shop.getSlug()).thenReturn(slug);
        when(shop.getLogoObjectKey()).thenReturn("shops/logo.png");
        when(shop.getDescription()).thenReturn("Flagship store");
        when(shop.getKycStatus()).thenReturn(KycStatus.APPROVED);
        when(shop.getStatus()).thenReturn(ShopStatus.ACTIVE);
        when(shop.getCreatedAt()).thenReturn(Instant.parse("2026-08-01T09:00:00Z"));
        return shop;
    }
}
