package com.ecommerce.authuser.shop.web.admin.list;

import com.ecommerce.authuser.common.web.RequestIdResolver;
import com.ecommerce.authuser.kyc.exception.InvalidAdminKycQueueQueryException;
import com.ecommerce.authuser.rbac.exception.AdminRbacPermissionDeniedException;
import com.ecommerce.authuser.shop.application.admin.list.ListAdminShopsService;
import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/shops")
@RequiredArgsConstructor
public class AdminShopsListController {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;

    private final ListAdminShopsService listAdminShopsService;

    @GetMapping
    public ResponseEntity<AdminShopsListResponse> listShops(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "kyc_status", required = false) String kycStatus,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size,
            @RequestHeader(name = "X-Request-ID", required = false) String requestId
    ) {
        UUID actorUserId = parseActorUserId(jwt);
        ShopStatus parsedStatus = parseShopStatus(status);
        KycStatus parsedKycStatus = parseKycStatus(kycStatus);
        int parsedPage = parsePositiveInt(page, DEFAULT_PAGE, Integer.MAX_VALUE);
        int parsedSize = parsePositiveInt(size, DEFAULT_SIZE, 100);
        String parsedSearch = parseSearch(q);

        ListAdminShopsService.Result result = listAdminShopsService.list(
                actorUserId, parsedStatus, parsedKycStatus, parsedSearch, parsedPage, parsedSize
        );

        return ResponseEntity.ok(new AdminShopsListResponse(
                result.items().stream()
                        .map(item -> new AdminShopsListResponse.Item(
                                item.id(),
                                item.name(),
                                item.slug(),
                                item.businessName(),
                                item.ownerUserId(),
                                item.status(),
                                item.kycStatus(),
                                item.createdAt(),
                                item.updatedAt()
                        ))
                        .toList(),
                new AdminShopsListResponse.Meta(
                        result.page(),
                        result.size(),
                        result.total(),
                        result.totalPages(),
                        RequestIdResolver.resolve(requestId)
                )
        ));
    }

    private UUID parseActorUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new AdminRbacPermissionDeniedException();
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new AdminRbacPermissionDeniedException();
        }
    }

    private ShopStatus parseShopStatus(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.strip())) {
            return null;
        }
        try {
            return ShopStatus.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidAdminKycQueueQueryException();
        }
    }

    private KycStatus parseKycStatus(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.strip())) {
            return null;
        }
        try {
            return KycStatus.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidAdminKycQueueQueryException();
        }
    }

    private int parsePositiveInt(String value, int defaultValue, int maxValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(value.strip());
            if (parsed < 1 || parsed > maxValue) {
                throw new InvalidAdminKycQueueQueryException();
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new InvalidAdminKycQueueQueryException();
        }
    }

    private String parseSearch(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) > 120) {
            throw new InvalidAdminKycQueueQueryException();
        }
        return normalized;
    }
}
