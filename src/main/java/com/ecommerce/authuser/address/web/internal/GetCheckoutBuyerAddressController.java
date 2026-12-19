package com.ecommerce.authuser.address.web.internal;

import com.ecommerce.authuser.address.repository.AddressRepository;
import com.ecommerce.authuser.common.web.RequestIdResolver;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/checkout-buyers")
public class GetCheckoutBuyerAddressController {
    private final AddressRepository addresses;
    private final String token;

    public GetCheckoutBuyerAddressController(AddressRepository addresses,
            @Value("${AUTH_USER_INTERNAL_TOKEN:}") String token) {
        this.addresses = addresses;
        this.token = token;
    }

    @GetMapping("/{buyerId}/addresses/{addressId}")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> get(@PathVariable UUID buyerId, @PathVariable UUID addressId,
            @RequestHeader(value = "X-Internal-Service-Token", required = false) String supplied,
            @RequestHeader(value = "X-Request-ID", required = false) String requestId) {
        if (token.isBlank() || supplied == null || !MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
            return error(HttpStatus.UNAUTHORIZED, "AUTH_TOKEN_INVALID", "Internal token không hợp lệ");
        var address = addresses.findByIdAndUser_IdAndDeletedAtIsNull(addressId, buyerId).orElse(null);
        if (address == null) return error(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "Không tìm thấy địa chỉ");
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("recipient_name", address.getRecipient());
        snapshot.put("phone", address.getPhone());
        snapshot.put("line1", address.getLine1());
        snapshot.put("line2", address.getLine2());
        snapshot.put("country_code", address.getCountryCode());
        snapshot.put("province_code", address.getProvinceCode());
        snapshot.put("province", address.getProvince());
        snapshot.put("ward_code", address.getWardCode());
        snapshot.put("ward", address.getWard());
        snapshot.put("district", address.getDistrict());
        snapshot.put("postal_code", address.getPostalCode());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("buyer_user_id", buyerId.toString());
        data.put("buyer_email", address.getUser().getEmail());
        data.put("address_id", addressId.toString());
        data.put("address_snapshot", snapshot);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("data", data,
                "meta", Map.of("request_id", RequestIdResolver.resolve(requestId))));
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(Map.of("error", Map.of("code", code, "message", message, "details", Map.of())));
    }
}
