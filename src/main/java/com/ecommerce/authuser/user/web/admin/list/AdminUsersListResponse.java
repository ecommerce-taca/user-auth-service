package com.ecommerce.authuser.user.web.admin.list;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminUsersListResponse(
        List<Item> data,
        Meta meta
) {

    public record Item(
            UUID id,
            String email,
            @JsonProperty("full_name") String fullName,
            String phone,
            String status,
            @JsonProperty("email_verified") boolean emailVerified,
            List<String> roles,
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
