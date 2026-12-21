package com.ecommerce.authuser.shop.application.admin.list;

import com.ecommerce.authuser.rbac.application.admin.AdminRbacAuthorizationService;
import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ListAdminShopsService {

    private final AdminRbacAuthorizationService authorizationService;
    private final ShopRepository shopRepository;

    @Transactional(readOnly = true)
    public Result list(UUID actorUserId, ShopStatus status, KycStatus kycStatus, String q, int page, int size) {
        authorizationService.requireShopRead(actorUserId);

        String normalizedQuery = (q == null || q.isBlank()) ? null : q.strip();
        PageRequest pageable = PageRequest.of(page - 1, size);
        Page<Shop> resultPage = shopRepository.findAllForAdmin(status, kycStatus, normalizedQuery, pageable);

        List<Item> items = resultPage.getContent().stream()
                .map(shop -> new Item(
                        shop.getId(),
                        shop.getName(),
                        shop.getSlug(),
                        shop.getBusinessName(),
                        shop.getOwner() != null ? shop.getOwner().getId() : null,
                        shop.getStatus().name(),
                        shop.getKycStatus().name(),
                        shop.getCreatedAt(),
                        shop.getUpdatedAt()
                ))
                .toList();

        int totalPages = resultPage.getTotalPages();
        return new Result(
                items,
                page,
                size,
                resultPage.getTotalElements(),
                totalPages == 0 ? 1 : totalPages
        );
    }

    public record Item(
            UUID id,
            String name,
            String slug,
            String businessName,
            UUID ownerUserId,
            String status,
            String kycStatus,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record Result(
            List<Item> items,
            int page,
            int size,
            long total,
            int totalPages
    ) {
    }
}
