package com.ecommerce.authuser.shop.application.snapshot;

import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.ShopStatus;

import java.time.Instant;
import java.util.UUID;

public record GetShopSnapshotResult(
        UUID shopId,
        String name,
        String slug,
        String logoObjectKey,
        ShopStatus status,
        KycStatus kycStatus,
        Long version,
        Instant updatedAt
) {
}
