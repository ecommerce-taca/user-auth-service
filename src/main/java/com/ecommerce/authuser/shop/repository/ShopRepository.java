package com.ecommerce.authuser.shop.repository;

import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

    Optional<Shop> findByIdAndDeletedAtIsNull(UUID shopId);

    Optional<Shop> findBySlugAndDeletedAtIsNull(String slug);

    Optional<Shop> findByOwner_IdAndDeletedAtIsNull(UUID ownerUserId);

    boolean existsByOwner_IdAndDeletedAtIsNull(UUID ownerUserId);

    boolean existsBySlug(String slug);

    boolean existsByTaxCode(String taxCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select shop
        from Shop shop
        where shop.id = :shopId
        and shop.deletedAt is null
        """)
    Optional<Shop> findByIdForUpdate(@Param("shopId") UUID shopId);

    Optional<Shop> findFirstByOwner_IdAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID ownerUserId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select shop
        from Shop shop
        where shop.owner.id = :ownerUserId
             and shop.deletedAt is null
        """)
    Optional<Shop> findByOwnerIdForUpdate(
            @Param("ownerUserId") UUID ownerUserId
    );

    boolean existsByTaxCodeAndIdNot(
            String taxCode,
            UUID shopId
    );

    @Query("""
        select s
        from Shop s
        where s.deletedAt is null
            and (:status is null or s.status = :status)
            and (:kycStatus is null or s.kycStatus = :kycStatus)
            and (
                :query is null
                or lower(s.name) like concat('%', lower(:query), '%')
                or lower(s.businessName) like concat('%', lower(:query), '%')
                or lower(s.slug) like concat('%', lower(:query), '%')
            )
        order by s.createdAt desc, s.id desc
        """)
    Page<Shop> findAllForAdmin(
            @Param("status") ShopStatus status,
            @Param("kycStatus") KycStatus kycStatus,
            @Param("query") String query,
            Pageable pageable
    );
}
