package com.ecommerce.authuser.shop.application.bankchange;

import com.ecommerce.authuser.audit.repository.AuditLogRepository;
import com.ecommerce.authuser.mfa.application.admin.AdminStepUpService;
import com.ecommerce.authuser.outbox.repository.OutboxEventRepository;
import com.ecommerce.authuser.outbox.security.OutboxPayloadProtector;
import com.ecommerce.authuser.rbac.domain.RbacKeys;
import com.ecommerce.authuser.rbac.domain.ScopeType;
import com.ecommerce.authuser.rbac.repository.UserRoleRepository;
import com.ecommerce.authuser.shop.domain.*;
import com.ecommerce.authuser.shop.exception.*;
import com.ecommerce.authuser.shop.port.BankAccountCryptoPort;
import com.ecommerce.authuser.shop.port.BankCatalogPort;
import com.ecommerce.authuser.shop.repository.*;
import com.ecommerce.authuser.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SellerBankChangeServiceTest {
    private final UUID ownerId = UUID.randomUUID(), reviewer = UUID.randomUUID(), session = UUID.randomUUID();
    private final ShopRepository shops = mock(ShopRepository.class);
    private final SellerBankChangeRequestRepository requests = mock(SellerBankChangeRequestRepository.class);
    private final UserRoleRepository roles = mock(UserRoleRepository.class);
    private final BankCatalogPort banks = mock(BankCatalogPort.class);
    private final BankAccountCryptoPort crypto = mock(BankAccountCryptoPort.class);
    private final AdminStepUpService stepUp = mock(AdminStepUpService.class);
    private final SellerBankChangeService service = new SellerBankChangeService(shops, requests, roles, banks,
            crypto, stepUp, mock(AuditLogRepository.class), mock(OutboxEventRepository.class), mock(OutboxPayloadProtector.class));
    private Shop shop;

    @BeforeEach void setup() {
        User owner = mock(User.class);
        when(owner.getId()).thenReturn(ownerId);
        shop = Shop.create(owner, "Shop", "shop", "Business", null, null);
        shop.updateBankAccount("OLD", "Old Bank", "OWNER", "1111", new byte[]{1}, "v1", Instant.now());
        shop.applyKycDecision(KycStatus.APPROVED);
        when(shops.findByOwner_IdAndDeletedAtIsNull(ownerId)).thenReturn(Optional.of(shop));
        when(shops.findByIdForUpdate(shop.getId())).thenReturn(Optional.of(shop));
        when(roles.existsByUser_IdAndRole_RoleKeyAndShop_IdAndRevokedAtIsNull(ownerId, RbacKeys.Roles.SELLER, shop.getId())).thenReturn(true);
        when(roles.countActiveRoles(reviewer, List.of(RbacKeys.Roles.FINANCE_OPS), ScopeType.SYSTEM)).thenReturn(1L);
    }

    @Test void requestKeepsOldAccountAndRequiresStepUp() {
        when(banks.findByCode("NEW")).thenReturn(Optional.of(new BankCatalogPort.BankInfo("NEW", "New Bank")));
        when(crypto.encrypt("1234567890")).thenReturn(new BankAccountCryptoPort.EncryptionResult(new byte[]{2}, "v1"));
        when(requests.save(any())).thenAnswer(call -> call.getArgument(0));
        var result = service.request(ownerId, session, "token", "new", "New Bank", "Owner", "1234567890", true);
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(shop.getBankName()).isEqualTo("Old Bank");
        verify(stepUp).require(eq(ownerId), eq(session), eq("token"), any());
    }

    @Test void superAdminWithoutFinanceRoleCannotReview() {
        assertThatThrownBy(() -> service.review(UUID.randomUUID(), session, "token", shop.getId(), UUID.randomUUID(), true, true, "ref"))
                .isInstanceOf(SellerPermissionDeniedException.class);
        verifyNoInteractions(stepUp);
    }

    @Test void approvalRequiresEvidenceAndExplicitVerification() {
        assertThatThrownBy(() -> service.review(reviewer, session, "token", shop.getId(), UUID.randomUUID(), true, false, "ref"))
                .isInstanceOf(InvalidSellerBankException.class);
        assertThat(shop.getBankName()).isEqualTo("Old Bank");
    }

    @Test void onlyApprovalActivatesNewAccount() {
        var change = SellerBankChangeRequest.create(shop.getId(), ownerId, "NEW", "New Bank", "OWNER", "7890", new byte[]{2}, "v1", Instant.now());
        when(requests.findByIdAndShopId(change.getId(), shop.getId())).thenReturn(Optional.of(change));
        when(crypto.decrypt(any(), eq("v1"))).thenReturn("1234567890");
        var result = service.review(reviewer, session, "token", shop.getId(), change.getId(), true, true, "evidence-1");
        assertThat(result.status()).isEqualTo("APPROVED");
        assertThat(shop.getBankName()).isEqualTo("New Bank");
        assertThat(shop.getBankVerifiedAt()).isNotNull();
        assertThatThrownBy(() -> service.review(reviewer, session, "token", shop.getId(), change.getId(), true, true, "evidence-1"))
                .isInstanceOf(ShopInvalidStateException.class);
    }

    @Test void rejectionKeepsOldAccount() {
        var change = SellerBankChangeRequest.create(shop.getId(), ownerId, "NEW", "New Bank", "OWNER", "7890", new byte[]{2}, "v1", Instant.now());
        when(requests.findByIdAndShopId(change.getId(), shop.getId())).thenReturn(Optional.of(change));
        assertThat(service.review(reviewer, session, "token", shop.getId(), change.getId(), false, false, "reason-1").status())
                .isEqualTo("REJECTED");
        assertThat(shop.getBankName()).isEqualTo("Old Bank");
        verifyNoInteractions(crypto);
    }
}
