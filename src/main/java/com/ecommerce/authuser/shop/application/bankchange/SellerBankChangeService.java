package com.ecommerce.authuser.shop.application.bankchange;

import com.ecommerce.authuser.audit.domain.AuditLog;
import com.ecommerce.authuser.audit.domain.AuditTargetType;
import com.ecommerce.authuser.audit.repository.AuditLogRepository;
import com.ecommerce.authuser.auth.exception.mfa.MfaStepUpRequiredException;
import com.ecommerce.authuser.mfa.application.admin.AdminStepUpService;
import com.ecommerce.authuser.outbox.domain.OutboxAggregateType;
import com.ecommerce.authuser.outbox.domain.OutboxEvent;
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
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SellerBankChangeService {
    private final ShopRepository shops;
    private final SellerBankChangeRequestRepository requests;
    private final UserRoleRepository roles;
    private final BankCatalogPort banks;
    private final BankAccountCryptoPort crypto;
    private final AdminStepUpService stepUp;
    private final AuditLogRepository audit;
    private final OutboxEventRepository outbox;
    private final OutboxPayloadProtector protector;

    @Transactional(noRollbackFor = MfaStepUpRequiredException.class)
    public View request(UUID userId, UUID sessionId, String token, String code, String bankName,
                        String accountName, String accountNumber, boolean confirmed) {
        Shop shop = shops.findByOwner_IdAndDeletedAtIsNull(userId).orElseThrow(ShopNotFoundException::new);
        requireOwner(userId, shop);
        requireActive(shop);
        Instant now = Instant.now();
        stepUp.require(userId, sessionId, token, now);
        shop = shops.findByIdForUpdate(shop.getId()).orElseThrow(ShopNotFoundException::new);
        requireOwner(userId, shop);
        requireActive(shop);
        if (requests.existsByShopIdAndStatus(shop.getId(), SellerBankChangeRequest.Status.PENDING)) {
            throw new ShopInvalidStateException();
        }
        if (!confirmed || code == null || bankName == null || accountName == null || accountNumber == null) {
            throw new InvalidSellerBankException();
        }
        code = code.strip().toUpperCase(Locale.ROOT);
        accountName = accountName.strip().toUpperCase(Locale.ROOT);
        accountNumber = accountNumber.strip();
        if (!code.matches("[A-Z0-9_-]{1,32}") || accountName.isBlank() || accountName.length() > 120
                || !accountNumber.matches("[0-9]{8,20}")) throw new InvalidSellerBankException();
        BankCatalogPort.BankInfo bank = banks.findByCode(code).orElseThrow(BankAccountInvalidException::new);
        if (!bank.name().equalsIgnoreCase(bankName.strip())) throw new BankAccountInvalidException();
        var encrypted = crypto.encrypt(accountNumber);
        var change = requests.save(SellerBankChangeRequest.create(shop.getId(), userId, bank.code(), bank.name(),
                accountName, accountNumber.substring(accountNumber.length() - 4), encrypted.ciphertext(), encrypted.keyVersion(), now));
        recordAudit(userId, shop.getId(), "SELLER_BANK_CHANGE_REQUESTED", change.getId(), now);
        notifyOwner(shop, change, "PENDING");
        return view(change);
    }

    @Transactional(readOnly = true)
    public View latest(UUID userId) {
        Shop shop = shops.findByOwner_IdAndDeletedAtIsNull(userId).orElseThrow(ShopNotFoundException::new);
        requireOwner(userId, shop);
        return requests.findFirstByShopIdOrderByCreatedAtDesc(shop.getId()).map(this::view)
                .orElseThrow(ShopNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Page<View> pending(UUID actor, Pageable pageable) {
        requireFinance(actor);
        return requests.findAllByStatusOrderByCreatedAtAsc(SellerBankChangeRequest.Status.PENDING, pageable).map(this::view);
    }

    @Transactional(noRollbackFor = MfaStepUpRequiredException.class)
    public BankDetails reveal(UUID actor, UUID session, String token, UUID shopId, UUID requestId) {
        requireFinance(actor);
        Instant now = Instant.now();
        stepUp.require(actor, session, token, now);
        var change = findPending(shopId, requestId);
        String number = crypto.decrypt(change.encryptedAccount(), change.getKeyVersion());
        recordAudit(actor, shopId, "SELLER_BANK_CHANGE_VIEWED", requestId, now);
        return new BankDetails(change.getBankCode(), change.getBankName(), change.getAccountName(), number);
    }

    @Transactional(noRollbackFor = MfaStepUpRequiredException.class)
    public View review(UUID actor, UUID session, String token, UUID shopId, UUID requestId,
                       boolean approved, boolean accountVerified, String evidence) {
        requireFinance(actor);
        Instant now = Instant.now();
        stepUp.require(actor, session, token, now);
        if (evidence == null || evidence.isBlank() || evidence.length() > 120 || (approved && !accountVerified)) {
            throw new InvalidSellerBankException();
        }
        Shop shop = shops.findByIdForUpdate(shopId).orElseThrow(ShopNotFoundException::new);
        requireActive(shop);
        var change = findPending(shopId, requestId);
        if (actor.equals(change.getRequestedBy())) throw new SellerPermissionDeniedException();
        if (approved) {
            // Confirm the encrypted value is readable before activating it.
            String number = crypto.decrypt(change.encryptedAccount(), change.getKeyVersion());
            if (!number.endsWith(change.getAccountLast4())) throw new BankAccountInvalidException();
            shop.activateVerifiedBankChange(change.getBankCode(), change.getBankName(), change.getAccountName(),
                    change.getAccountLast4(), change.encryptedAccount(), change.getKeyVersion(), now);
        }
        change.review(actor, approved, evidence.strip(), now);
        recordAudit(actor, shopId, approved ? "SELLER_BANK_CHANGE_APPROVED" : "SELLER_BANK_CHANGE_REJECTED", requestId, now);
        notifyOwner(shop, change, change.getStatus().name());
        return view(change);
    }

    private SellerBankChangeRequest findPending(UUID shopId, UUID id) {
        var change = requests.findByIdAndShopId(id, shopId).orElseThrow(ShopNotFoundException::new);
        if (change.getStatus() != SellerBankChangeRequest.Status.PENDING) throw new ShopInvalidStateException();
        return change;
    }

    private void requireOwner(UUID user, Shop shop) {
        if (user == null || !roles.existsByUser_IdAndRole_RoleKeyAndShop_IdAndRevokedAtIsNull(
                user, RbacKeys.Roles.SELLER, shop.getId()) || !user.equals(shop.getOwner().getId())) {
            throw new SellerPermissionDeniedException();
        }
    }

    private void requireFinance(UUID user) {
        if (user == null || roles.countActiveRoles(user, java.util.List.of(RbacKeys.Roles.FINANCE_OPS), ScopeType.SYSTEM) == 0) {
            throw new SellerPermissionDeniedException();
        }
    }

    private void requireActive(Shop shop) {
        if (shop.getStatus() != ShopStatus.ACTIVE || shop.getKycStatus() != KycStatus.APPROVED) {
            throw new ShopInvalidStateException();
        }
    }

    private void recordAudit(UUID actor, UUID shop, String action, UUID request, Instant now) {
        audit.save(AuditLog.create(actor, action, AuditTargetType.SHOP, shop, null,
                Map.of("bank_change_request_id", request.toString()), null, now));
    }

    private void notifyOwner(Shop shop, SellerBankChangeRequest change, String status) {
        var user = shop.getOwner();
        if (user.getEmail() == null || user.getEmailVerifiedAt() == null) return;
        String type = "SELLER_BANK_CHANGE_UPDATED";
        var payload = Map.<String, Object>of("command_type", type, "user_id", user.getId().toString(),
                "channel", "EMAIL", "recipient", user.getEmail(), "template", "seller-bank-change-v1",
                "dedupe_key", "bank-change:" + change.getId() + ":" + status,
                "data", Map.of("status", status));
        outbox.save(OutboxEvent.create(OutboxAggregateType.USER, user.getId(), type, (short) 1,
                user.getId().toString(), protector.protect(type, payload)));
    }

    private View view(SellerBankChangeRequest c) {
        return new View(c.getId(), c.getShopId(), c.getBankName(), "********" + c.getAccountLast4(),
                c.getStatus().name(), c.getCreatedAt(), c.getReviewedAt());
    }

    public record View(UUID id, @JsonProperty("shop_id") UUID shopId, @JsonProperty("bank_name") String bankName,
                       @JsonProperty("masked_account") String maskedAccount, String status,
                       @JsonProperty("created_at") Instant createdAt, @JsonProperty("reviewed_at") Instant reviewedAt) {}
    public record BankDetails(@JsonProperty("bank_code") String bankCode, @JsonProperty("bank_name") String bankName,
                              @JsonProperty("account_name") String accountName, @JsonProperty("account_number") String accountNumber) {
        @Override public String toString() { return "BankDetails[REDACTED]"; }
    }
}
