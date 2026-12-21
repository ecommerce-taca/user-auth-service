package com.ecommerce.authuser.shop.application.admin.list;

import com.ecommerce.authuser.rbac.application.admin.AdminRbacAuthorizationService;
import com.ecommerce.authuser.rbac.exception.AdminRbacPermissionDeniedException;
import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.domain.ShopStatus;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.user.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListAdminShopsServiceTest {

    @Test
    void listShops_returnsSafeShopProjection() {
        AdminRbacAuthorizationService auth = mock(AdminRbacAuthorizationService.class);
        ShopRepository shopRepo = mock(ShopRepository.class);
        ListAdminShopsService service = new ListAdminShopsService(auth, shopRepo);

        UUID actorId = UUID.randomUUID();
        User owner = User.registerBuyer("seller@example.com", "seller@example.com", "hash", "Seller", "0900000001", "0900000001");
        Shop shop = Shop.create(owner, "Taca Store", "taca-store", "Taca Co", "0312345678", "desc");
        PageRequest pageable = PageRequest.of(0, 20);
        when(shopRepo.findAllForAdmin(eq(ShopStatus.DRAFT), eq(KycStatus.DRAFT), eq("taca"), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(shop), pageable, 1));

        ListAdminShopsService.Result result = service.list(actorId, ShopStatus.DRAFT, KycStatus.DRAFT, " taca ", 1, 20);

        assertEquals(1, result.total());
        assertEquals("Taca Store", result.items().get(0).name());
        assertEquals("taca-store", result.items().get(0).slug());
        assertEquals(owner.getId(), result.items().get(0).ownerUserId());
    }

    @Test
    void listShops_deniesWithoutShopReadPermission() {
        AdminRbacAuthorizationService auth = mock(AdminRbacAuthorizationService.class);
        ShopRepository shopRepo = mock(ShopRepository.class);
        ListAdminShopsService service = new ListAdminShopsService(auth, shopRepo);

        UUID actorId = UUID.randomUUID();
        doThrow(new AdminRbacPermissionDeniedException()).when(auth).requireShopRead(actorId);

        assertThrows(AdminRbacPermissionDeniedException.class, () -> service.list(actorId, null, null, null, 1, 20));
    }
}
