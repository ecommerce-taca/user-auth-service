package com.ecommerce.authuser.shop.application.snapshot;

import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.ecommerce.authuser.shop.exception.InvalidPublicShopQueryException;
import com.ecommerce.authuser.shop.exception.ShopNotFoundException;
import com.ecommerce.authuser.shop.repository.ShopRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the authoritative current Shop state (status, kyc_status, version)
 * directly from the database for internal service-to-service snapshot fallback
 * (e.g. product-catalog-service).
 */
@Service
@RequiredArgsConstructor
public class GetShopSnapshotService {

    private final ShopRepository shopRepository;

    @Transactional(readOnly = true)
    public GetShopSnapshotResult get(GetShopSnapshotQuery query) {
        if (query == null || query.shopId() == null) {
            throw new InvalidPublicShopQueryException();
        }

        Shop shop = shopRepository
                .findByIdAndDeletedAtIsNull(query.shopId())
                .orElseThrow(ShopNotFoundException::new);

        if (shop.getStatus() == ShopStatus.DELETED) {
            throw new ShopNotFoundException();
        }

        return new GetShopSnapshotResult(
                shop.getId(),
                shop.getName(),
                shop.getSlug(),
                shop.getLogoObjectKey(),
                shop.getStatus(),
                shop.getKycStatus(),
                shop.getVersion(),
                shop.getUpdatedAt()
        );
    }
}
