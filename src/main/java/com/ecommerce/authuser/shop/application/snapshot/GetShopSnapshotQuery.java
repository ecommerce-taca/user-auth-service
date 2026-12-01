package com.ecommerce.authuser.shop.application.snapshot;

import java.util.UUID;

public record GetShopSnapshotQuery(
        UUID shopId
) {
}
