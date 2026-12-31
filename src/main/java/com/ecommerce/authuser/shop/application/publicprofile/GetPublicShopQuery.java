package com.ecommerce.authuser.shop.application.publicprofile;

import java.util.UUID;

public record GetPublicShopQuery(
        UUID shopId,
        String slug,
        UUID actorUserId
) {

    public GetPublicShopQuery(UUID shopId) {
        this(shopId, null, null);
    }

    public GetPublicShopQuery(UUID shopId, String slug) {
        this(shopId, slug, null);
    }

    public static GetPublicShopQuery byId(UUID shopId) {
        return new GetPublicShopQuery(shopId, null, null);
    }

    public static GetPublicShopQuery byId(UUID shopId, UUID actorUserId) {
        return new GetPublicShopQuery(shopId, null, actorUserId);
    }

    public static GetPublicShopQuery bySlug(String slug) {
        return new GetPublicShopQuery(null, slug, null);
    }

    public static GetPublicShopQuery bySlug(String slug, UUID actorUserId) {
        return new GetPublicShopQuery(null, slug, actorUserId);
    }
}
