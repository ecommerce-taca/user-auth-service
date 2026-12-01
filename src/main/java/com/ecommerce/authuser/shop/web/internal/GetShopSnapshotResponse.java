package com.ecommerce.authuser.shop.web.internal;

import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

public record GetShopSnapshotResponse(
        Data data,
        Meta meta
) {

    public record Data(
            @JsonProperty("shop_id")
            UUID shopId,

            String name,

            String slug,

            @JsonProperty("logo_url")
            String logoUrl,

            ShopStatus status,

            @JsonProperty("kyc_status")
            KycStatus kycStatus,

            Long version,

            @JsonProperty("updated_at")
            Instant updatedAt
    ) {
    }

    public record Meta(
            @JsonProperty("request_id")
            String requestId
    ) {
    }
}
