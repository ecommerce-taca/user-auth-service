package com.ecommerce.authuser.shop.web.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class GetPickupAddressControllerTest {
    private final AtomicReference<Shop> stored = new AtomicReference<>();
    private final ShopRepository shops = (ShopRepository) Proxy.newProxyInstance(
            ShopRepository.class.getClassLoader(), new Class<?>[]{ShopRepository.class},
            (proxy, method, args) -> {
                if (method.getName().equals("findByIdAndDeletedAtIsNull")) return Optional.ofNullable(stored.get());
                throw new UnsupportedOperationException(method.getName());
            });
    private final GetPickupAddressController controller = new GetPickupAddressController(shops, "secret");
    private final UUID shopId = UUID.randomUUID();

    @Test void rejectsMissingOrWrongInternalToken() {
        assertEquals(401, controller.get(shopId, null, null).getStatusCode().value());
        assertEquals(401, controller.get(shopId, "wrong", null).getStatusCode().value());
    }

    @Test void returns404ForMissingShopAnd409ForIncompleteWarehouse() {
        assertEquals(404, controller.get(shopId, "secret", null).getStatusCode().value());
        Shop shop = Shop.create(null, "Shop", "shop", "Business", null, null);
        shop.updateWarehouseSnapshot(Map.of("warehouse_name", "Warehouse"));
        stored.set(shop);
        assertEquals(409, controller.get(shopId, "secret", null).getStatusCode().value());
    }

    @Test void returnsOnlyPickupSnapshotWithDefaultCodEnabled() {
        Shop shop = Shop.create(null, "Shop", "shop", "Business", null, null);
        shop.updateWarehouseSnapshot(Map.of("warehouse_name", "Kho", "contact_name", "Seller",
                "contact_phone", "+84901234567", "address", Map.of("line1", "15 Le Loi", "ward", "Ben Thanh",
                        "province", "HCM")));
        stored.set(shop);
        var result = controller.get(shopId, "secret", "request-1");
        assertEquals(200, result.getStatusCode().value());
        @SuppressWarnings("unchecked") Map<String, Object> data = (Map<String, Object>) result.getBody().get("data");
        assertEquals(true, data.get("cod_enabled"));
        assertEquals(shopId.toString(), data.get("shop_id"));
        assertFalse(data.containsKey("owner_user_id"));
    }
}
