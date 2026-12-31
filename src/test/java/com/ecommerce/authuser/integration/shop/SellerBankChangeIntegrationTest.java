package com.ecommerce.authuser.integration.shop;

import com.ecommerce.authuser.mfa.application.admin.AdminStepUpService;
import com.ecommerce.authuser.rbac.domain.RbacKeys;
import com.ecommerce.authuser.rbac.domain.UserRole;
import com.ecommerce.authuser.shop.application.bankchange.SellerBankChangeService;
import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.support.base.BaseIntegrationTest;
import com.ecommerce.authuser.support.builder.ShopTestBuilder;
import com.ecommerce.authuser.support.builder.UserTestBuilder;
import com.ecommerce.authuser.user.domain.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class SellerBankChangeIntegrationTest extends BaseIntegrationTest {
    @Autowired SellerBankChangeService changes;
    @Autowired ShopRepository shops;
    @Autowired EntityManager entityManager;
    @MockitoBean AdminStepUpService stepUp;

    @Test void persistsPendingThenActivatesOnlyAfterFinanceApproval() {
        User owner = userRepository.saveAndFlush(UserTestBuilder.aUser().withEmail("bank-owner-" + UUID.randomUUID() + "@test.com").build());
        User finance = userRepository.saveAndFlush(UserTestBuilder.aUser().withEmail("bank-finance-" + UUID.randomUUID() + "@test.com").build());
        var shop = shops.saveAndFlush(ShopTestBuilder.forOwner(owner).withSlug("bank-" + UUID.randomUUID()).build());
        shop.updateBankAccount("OLD", "Old Bank", "OWNER", "1111", new byte[]{1}, "old", Instant.now());
        shop.applyKycDecision(KycStatus.APPROVED);
        shops.saveAndFlush(shop);
        var sellerRole = roleRepository.findByRoleKey(RbacKeys.Roles.SELLER).orElseThrow();
        var financeRole = roleRepository.findByRoleKey(RbacKeys.Roles.FINANCE_OPS).orElseThrow();
        userRoleRepository.saveAndFlush(UserRole.assign(owner, sellerRole, shop, owner.getId()));
        userRoleRepository.saveAndFlush(UserRole.assign(finance, financeRole, null, finance.getId()));
        UUID shopId = shop.getId(), ownerId = owner.getId(), financeId = finance.getId(), session = UUID.randomUUID();

        var pending = changes.request(ownerId, session, "step-up", "MOCK_BANK", "Mock Bank", "OWNER", "1234567890", true);
        entityManager.flush();
        entityManager.clear();
        assertThat(shops.findById(shopId).orElseThrow().getBankName()).isEqualTo("Old Bank");
        assertThat(pending.status()).isEqualTo("PENDING");

        var approved = changes.review(financeId, session, "step-up", shopId, pending.id(), true, true, "bank-evidence-123");
        entityManager.flush();
        entityManager.clear();
        assertThat(approved.status()).isEqualTo("APPROVED");
        assertThat(shops.findById(shopId).orElseThrow().getBankName()).isEqualTo("Mock Bank");
        assertThat(shops.findById(shopId).orElseThrow().getBankVerifiedAt()).isNotNull();
        assertThat(changes.latest(ownerId).status()).isEqualTo("APPROVED");
    }
}
