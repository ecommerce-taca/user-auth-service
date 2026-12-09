package com.ecommerce.authuser.shop.application.publicprofile;

import java.util.UUID;

public record GetPublicShopQuery(
        UUID shopId,
        String slug
) {

    public GetPublicShopQuery(UUID shopId) {
        this(shopId, null);
    }

    public static GetPublicShopQuery byId(UUID shopId) {
        return new GetPublicShopQuery(shopId, null);
    }

    public static GetPublicShopQuery bySlug(String slug) {
        return new GetPublicShopQuery(null, slug);
    }
}
