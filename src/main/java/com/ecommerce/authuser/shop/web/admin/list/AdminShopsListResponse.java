package com.ecommerce.authuser.shop.web.admin.list;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminShopsListResponse(
        List<Item> data,
        Meta meta
) {

    public record Item(
            UUID id,
            String name,
            String slug,
            @JsonProperty("business_name") String businessName,
            @JsonProperty("owner_user_id") UUID ownerUserId,
            String status,
            @JsonProperty("kyc_status") String kycStatus,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("updated_at") Instant updatedAt
    ) {
    }

    public record Meta(
            int page,
            int size,
            long total,
            @JsonProperty("total_pages") int totalPages,
            @JsonProperty("request_id") String requestId
    ) {
    }
}
