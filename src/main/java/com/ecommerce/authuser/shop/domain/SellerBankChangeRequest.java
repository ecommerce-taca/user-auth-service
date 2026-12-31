package com.ecommerce.authuser.shop.domain;

import com.ecommerce.authuser.common.id.UuidV7Generator;
import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(name = "seller_bank_change_requests")
public class SellerBankChangeRequest {
    public enum Status { PENDING, APPROVED, REJECTED }

    @Id @Column(columnDefinition = "BINARY(16)") private UUID id;
    @Column(name = "shop_id", nullable = false, columnDefinition = "BINARY(16)") private UUID shopId;
    @Column(name = "requested_by", nullable = false, columnDefinition = "BINARY(16)") private UUID requestedBy;
    @Column(name = "bank_code", nullable = false, length = 32) private String bankCode;
    @Column(name = "bank_name", nullable = false, length = 120) private String bankName;
    @Column(name = "account_name", nullable = false, length = 120) private String accountName;
    @Column(name = "account_last4", nullable = false, length = 4) private String accountLast4;
    @Getter(lombok.AccessLevel.NONE)
    @Column(name = "account_ciphertext", nullable = false, columnDefinition = "VARBINARY(2048)") private byte[] ciphertext;
    @Column(name = "key_version", nullable = false, length = 32) private String keyVersion;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private Status status;
    @Column(name = "reviewed_by", columnDefinition = "BINARY(16)") private UUID reviewedBy;
    @Column(name = "evidence_reference", length = 120) private String evidenceReference;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "reviewed_at") private Instant reviewedAt;

    protected SellerBankChangeRequest() {}

    public static SellerBankChangeRequest create(UUID shopId, UUID userId, String code, String bank,
            String name, String last4, byte[] encrypted, String keyVersion, Instant now) {
        SellerBankChangeRequest request = new SellerBankChangeRequest();
        request.id = UuidV7Generator.generate();
        request.shopId = shopId; request.requestedBy = userId;
        request.bankCode = code; request.bankName = bank; request.accountName = name;
        request.accountLast4 = last4; request.ciphertext = encrypted.clone(); request.keyVersion = keyVersion;
        request.status = Status.PENDING; request.createdAt = now;
        return request;
    }

    public byte[] encryptedAccount() { return ciphertext.clone(); }

    public void review(UUID reviewer, boolean approved, String reference, Instant now) {
        if (status != Status.PENDING || reviewer == null || reviewer.equals(requestedBy)
                || reference == null || reference.isBlank() || reference.length() > 120 || now == null) {
            throw new IllegalStateException("Invalid bank change review");
        }
        status = approved ? Status.APPROVED : Status.REJECTED;
        reviewedBy = reviewer; evidenceReference = reference; reviewedAt = now;
    }
}
