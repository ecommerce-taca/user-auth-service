package com.ecommerce.authuser.shop.application.snapshot;

import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.ecommerce.authuser.shop.exception.InvalidPublicShopQueryException;
import com.ecommerce.authuser.shop.exception.ShopNotFoundException;
import com.ecommerce.authuser.shop.repository.ShopRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Internal read-through snapshot of shop identity, status, and KYC state for
 * downstream services (e.g. product-catalog-service publish gate fallback for BUG-058).
 */
@Service
@RequiredArgsConstructor
public class GetShopSnapshotService {

    private final ShopRepository shopRepository;

    @Transactional(readOnly = true)
    public ShopSnapshotResult get(UUID shopId) {
        if (shopId == null) {
            throw new InvalidPublicShopQueryException();
        }

        Shop shop = shopRepository
                .findByIdAndDeletedAtIsNull(shopId)
                .orElseThrow(ShopNotFoundException::new);

        if (shop.getStatus() == ShopStatus.DELETED) {
            throw new ShopNotFoundException();
        }

        return new ShopSnapshotResult(
                shop.getId(),
                shop.getName(),
                shop.getSlug(),
                null,
                shop.getStatus().name(),
                shop.getKycStatus().name(),
                shop.getVersion() == null ? 1L : shop.getVersion(),
                shop.getUpdatedAt() == null ? Instant.now() : shop.getUpdatedAt()
        );
    }

    public record ShopSnapshotResult(
            UUID shopId,
            String name,
            String slug,
            String logoUrl,
            String status,
            String kycStatus,
            long version,
            Instant updatedAt
    ) {}
}
