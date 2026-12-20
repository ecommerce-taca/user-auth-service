package com.ecommerce.authuser.shop.web.internal;

import com.ecommerce.authuser.common.web.RequestIdResolver;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/shops")
public class GetPickupAddressController {
    private final ShopRepository shops;
    private final String token;

    public GetPickupAddressController(ShopRepository shops,
            @Value("${AUTH_USER_INTERNAL_TOKEN:}") String token) {
        this.shops = shops; this.token = token;
    }

    @GetMapping("/{shopId}/pickup-address")
    public ResponseEntity<Map<String, Object>> get(@PathVariable UUID shopId,
            @RequestHeader(value = "X-Internal-Service-Token", required = false) String provided,
            @RequestHeader(value = "X-Request-ID", required = false) String requestId) {
        if (token.isBlank() || provided == null || !MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8)))
            return error(HttpStatus.UNAUTHORIZED, "AUTH_TOKEN_INVALID", "Internal token không hợp lệ");
        Shop shop = shops.findByIdAndDeletedAtIsNull(shopId).orElse(null);
        if (shop == null) return error(HttpStatus.NOT_FOUND, "SHOP_NOT_FOUND", "Không tìm thấy gian hàng");
        Map<String, Object> warehouse = shop.getWarehouseSnapshot();
        if (warehouse == null || !valid(warehouse.get("warehouse_name")) || !valid(warehouse.get("contact_name"))
                || !valid(warehouse.get("contact_phone")) || !(warehouse.get("address") instanceof Map<?, ?> address)
                || !valid(address.get("line1")) || !valid(address.get("ward")) || !valid(address.get("province")))
            return error(HttpStatus.CONFLICT, "SHOP_WAREHOUSE_MISSING", "Shop chưa hoàn tất địa chỉ lấy hàng");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shop_id", shopId.toString());
        data.put("warehouse_name", warehouse.get("warehouse_name"));
        data.put("contact_name", warehouse.get("contact_name"));
        data.put("contact_phone", warehouse.get("contact_phone"));
        data.put("address", warehouse.get("address"));
        data.put("cod_enabled", !Boolean.FALSE.equals(warehouse.get("cod_enabled")));
        data.put("updated_at", shop.getUpdatedAt());
        return ResponseEntity.ok(Map.of("data", data,
                "meta", Map.of("request_id", RequestIdResolver.resolve(requestId))));
    }

    private static boolean valid(Object value) { return value instanceof String text && !text.isBlank(); }
    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of("error", Map.of("code", code,
                "message", message, "details", Map.of())));
    }
}
