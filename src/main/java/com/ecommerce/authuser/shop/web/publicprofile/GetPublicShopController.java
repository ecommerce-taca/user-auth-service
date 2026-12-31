package com.ecommerce.authuser.shop.web.publicprofile;

import com.ecommerce.authuser.common.id.CanonicalUuidParser;

import com.ecommerce.authuser.common.web.RequestIdResolver;
import com.ecommerce.authuser.shop.application.publicprofile.GetPublicShopQuery;
import com.ecommerce.authuser.shop.application.publicprofile.GetPublicShopResult;
import com.ecommerce.authuser.shop.application.publicprofile.GetPublicShopService;

import com.ecommerce.authuser.shop.exception.InvalidPublicShopQueryException;

import com.ecommerce.authuser.shop.port.ShopAssetUrlPort;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shops")
@RequiredArgsConstructor
public class GetPublicShopController {

    private static final int MIN_SLUG_LENGTH = 3;
    private static final int MAX_SLUG_LENGTH = 160;
    private static final String SLUG_PATTERN = "[a-z0-9]+(?:-[a-z0-9]+)*";

    private final GetPublicShopService getPublicShopService;

    private final ShopAssetUrlPort shopAssetUrlPort;

    @GetMapping("/{shopId}")
    public ResponseEntity<GetPublicShopResponse> getPublicShop(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String shopId,
            @RequestHeader(name = "X-Request-ID", required = false) String requestId
    ) {

        UUID actorUserId = resolveActorUserId(jwt);

        GetPublicShopQuery query = toQuery(shopId, actorUserId);

        GetPublicShopResult result =
                getPublicShopService.get(query);

        String logoUrl =
                shopAssetUrlPort.resolveLogoUrl(
                        result.logoObjectKey()
                );

        GetPublicShopResponse response =
                new GetPublicShopResponse(
                        new GetPublicShopResponse.Data(
                                result.shopId(),
                                result.name(),
                                result.slug(),
                                logoUrl,
                                result.description(),
                                result.verified(),
                                result.status(),
                                result.followerCount(),
                                result.following(),
                                result.createdAt()
                        ),
                        new GetPublicShopResponse.Meta(
                                RequestIdResolver.resolve(requestId)
                        )
                );

        return ResponseEntity.ok(
                response
        );
    }

    private UUID resolveActorUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            return null;
        }

        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private GetPublicShopQuery toQuery(String identifier, UUID actorUserId) {
        if (identifier == null || identifier.isBlank()) {
            throw new InvalidPublicShopQueryException();
        }

        try {
            UUID parsedShopId = CanonicalUuidParser.parse(
                    identifier,
                    InvalidPublicShopQueryException::new
            );
            return GetPublicShopQuery.byId(parsedShopId, actorUserId);
        } catch (InvalidPublicShopQueryException ignored) {
            return GetPublicShopQuery.bySlug(validateSlug(identifier), actorUserId);
        }
    }

    private String validateSlug(String value) {
        String slug = value.strip().toLowerCase(Locale.ROOT);
        int length = slug.codePointCount(0, slug.length());

        if (length < MIN_SLUG_LENGTH
                || length > MAX_SLUG_LENGTH
                || !slug.matches(SLUG_PATTERN)) {
            throw new InvalidPublicShopQueryException();
        }

        return slug;
    }
}
