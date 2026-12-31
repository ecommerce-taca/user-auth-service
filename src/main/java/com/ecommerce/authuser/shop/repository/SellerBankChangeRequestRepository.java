package com.ecommerce.authuser.shop.repository;

import com.ecommerce.authuser.shop.domain.SellerBankChangeRequest;
import com.ecommerce.authuser.shop.domain.SellerBankChangeRequest.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.UUID;

public interface SellerBankChangeRequestRepository extends JpaRepository<SellerBankChangeRequest, UUID> {
    boolean existsByShopIdAndStatus(UUID shopId, Status status);
    Optional<SellerBankChangeRequest> findByIdAndShopId(UUID id, UUID shopId);
    Optional<SellerBankChangeRequest> findFirstByShopIdOrderByCreatedAtDesc(UUID shopId);
    Page<SellerBankChangeRequest> findAllByStatusOrderByCreatedAtAsc(Status status, Pageable pageable);
}
