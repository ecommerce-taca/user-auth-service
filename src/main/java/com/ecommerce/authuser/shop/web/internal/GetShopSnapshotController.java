package com.ecommerce.authuser.shop.web.internal;

import com.ecommerce.authuser.common.id.CanonicalUuidParser;
import com.ecommerce.authuser.common.web.RequestIdResolver;
import com.ecommerce.authuser.internal.security.InternalServiceTokenVerifier;
import com.ecommerce.authuser.shop.application.snapshot.GetShopSnapshotQuery;
import com.ecommerce.authuser.shop.application.snapshot.GetShopSnapshotResult;
import com.ecommerce.authuser.shop.application.snapshot.GetShopSnapshotService;
import com.ecommerce.authuser.shop.exception.InvalidPublicShopQueryException;
import com.ecommerce.authuser.shop.port.ShopAssetUrlPort;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Internal endpoint for product-catalog-service read-through ShopSnapshot fallback.
 * Not routed by the API Gateway; callers authenticate with {@code X-Internal-Service-Token}.
 */
@RestController
@RequestMapping("/api/v1/internal/shops")
@RequiredArgsConstructor
public class GetShopSnapshotController {

    private final InternalServiceTokenVerifier internalServiceTokenVerifier;
    private final GetShopSnapshotService getShopSnapshotService;
    private final ShopAssetUrlPort shopAssetUrlPort;

    @GetMapping("/{shopId}/snapshot")
    public ResponseEntity<GetShopSnapshotResponse> getSnapshot(
            @PathVariable String shopId,
            @RequestHeader(name = "X-Internal-Service-Token", required = false) String internalToken,
            @RequestHeader(name = "X-Request-ID", required = false) String requestId
    ) {
        internalServiceTokenVerifier.verify(internalToken);

        UUID parsedShopId =
                CanonicalUuidParser.parse(
                        shopId,
                        InvalidPublicShopQueryException::new
                );

        GetShopSnapshotResult result =
                getShopSnapshotService.get(
                        new GetShopSnapshotQuery(parsedShopId)
                );

        String logoUrl =
                shopAssetUrlPort.resolveLogoUrl(
                        result.logoObjectKey()
                );

        GetShopSnapshotResponse response =
                new GetShopSnapshotResponse(
                        new GetShopSnapshotResponse.Data(
                                result.shopId(),
                                result.name(),
                                result.slug(),
                                logoUrl,
                                result.status(),
                                result.kycStatus(),
                                result.version(),
                                result.updatedAt()
                        ),
                        new GetShopSnapshotResponse.Meta(
                                RequestIdResolver.resolve(requestId)
                        )
                );

        return ResponseEntity.ok(response);
    }
}
