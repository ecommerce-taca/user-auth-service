package com.ecommerce.authuser.shop.web.bankchange;

import com.ecommerce.authuser.auth.exception.mfa.MfaAuthenticationRequiredException;
import com.ecommerce.authuser.shop.application.bankchange.SellerBankChangeService;
import com.ecommerce.authuser.shop.exception.InvalidSellerBankException;
import com.ecommerce.authuser.shop.web.onboarding.bank.UpdateSellerBankRequest;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class SellerBankChangeController {
    private final SellerBankChangeService service;

    @PostMapping("/api/v1/seller/bank-change-requests")
    public ResponseEntity<SellerBankChangeService.View> request(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "X-MFA-Step-Up", required = false) String token,
            @RequestBody UpdateSellerBankRequest body) {
        if (body == null || body.invalid()) throw new InvalidSellerBankException();
        var actor = actor(jwt);
        return ResponseEntity.accepted().body(service.request(actor.user(), actor.session(), token,
                body.bankCode(), body.bankName(), body.accountName(), body.accountNumber(), body.confirmAccountName()));
    }

    @GetMapping("/api/v1/seller/bank-change-requests/latest")
    public SellerBankChangeService.View latest(@AuthenticationPrincipal Jwt jwt) {
        return service.latest(actor(jwt).user());
    }

    @GetMapping("/api/v1/admin/seller-bank-change-requests")
    public Page<SellerBankChangeService.View> pending(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new InvalidSellerBankException();
        return service.pending(actor(jwt).user(), PageRequest.of(page, size));
    }

    @PostMapping("/api/v1/admin/shops/{shopId}/bank-change-requests/{requestId}/details")
    public ResponseEntity<SellerBankChangeService.BankDetails> details(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "X-MFA-Step-Up", required = false) String token,
            @PathVariable UUID shopId, @PathVariable UUID requestId) {
        var actor = actor(jwt);
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(service.reveal(actor.user(), actor.session(), token, shopId, requestId));
    }

    @PostMapping("/api/v1/admin/shops/{shopId}/bank-change-requests/{requestId}/review")
    public SellerBankChangeService.View review(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "X-MFA-Step-Up", required = false) String token,
            @PathVariable UUID shopId, @PathVariable UUID requestId, @RequestBody Review body) {
        if (body == null || body.approved() == null) throw new InvalidSellerBankException();
        var actor = actor(jwt);
        return service.review(actor.user(), actor.session(), token, shopId, requestId, body.approved(),
                Boolean.TRUE.equals(body.accountVerified()), body.evidenceReference());
    }

    public record Review(Boolean approved, @JsonProperty("account_verified") Boolean accountVerified,
                         @JsonProperty("evidence_reference") String evidenceReference) {}
    private record Actor(UUID user, UUID session) {}
    private Actor actor(Jwt jwt) {
        try {
            return new Actor(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString("session_id")));
        } catch (RuntimeException ex) {
            throw new MfaAuthenticationRequiredException();
        }
    }
}
