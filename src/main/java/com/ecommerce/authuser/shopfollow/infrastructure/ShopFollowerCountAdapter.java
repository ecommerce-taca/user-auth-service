package com.ecommerce.authuser.shopfollow.infrastructure;

import com.ecommerce.authuser.shop.port.ShopFollowerCountPort;
import com.ecommerce.authuser.shopfollow.domain.ShopFollowId;
import com.ecommerce.authuser.shopfollow.repository.ShopFollowRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ShopFollowerCountAdapter implements ShopFollowerCountPort {

    private final ShopFollowRepository shopFollowRepository;

    @Override
    public long countFollowers(UUID shopId) {

        Objects.requireNonNull(
                shopId,
                "shopId must not be null"
        );

        return shopFollowRepository.countById_ShopId(shopId);
    }

    @Override
    public boolean isFollowing(UUID shopId, UUID userId) {

        Objects.requireNonNull(
                shopId,
                "shopId must not be null"
        );

        Objects.requireNonNull(
                userId,
                "userId must not be null"
        );

        return shopFollowRepository.existsById(new ShopFollowId(userId, shopId));
    }
}
