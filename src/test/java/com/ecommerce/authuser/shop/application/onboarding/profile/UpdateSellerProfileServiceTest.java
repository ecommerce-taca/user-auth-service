package com.ecommerce.authuser.shop.application.onboarding.profile;

import com.ecommerce.authuser.rbac.domain.RbacKeys;
import com.ecommerce.authuser.rbac.repository.UserRoleRepository;
import com.ecommerce.authuser.shop.domain.OnboardingStep;
import com.ecommerce.authuser.shop.domain.SellerOnboarding;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.exception.InvalidSellerProfileException;
import com.ecommerce.authuser.shop.exception.TaxCodeAlreadyExistsException;
import com.ecommerce.authuser.shop.repository.SellerOnboardingRepository;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.user.domain.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UpdateSellerProfileServiceTest {

    private final ShopRepository shopRepository = mock(ShopRepository.class);
    private final SellerOnboardingRepository sellerOnboardingRepository = mock(SellerOnboardingRepository.class);
    private final UserRoleRepository userRoleRepository = mock(UserRoleRepository.class);

    private final UpdateSellerProfileService service = new UpdateSellerProfileService(
            shopRepository,
            sellerOnboardingRepository,
            userRoleRepository
    );

    private UUID userId;
    private User owner;

    @BeforeEach
    void setUp() {
        userId = UUID.fromString("01912f31-7a1b-7c12-9c55-8b1c34a6d900");
        owner = mock(User.class);
        when(owner.getId()).thenReturn(userId);
    }

    @Test
    void update_shouldKeepExistingTaxCodeWhenOmittedAndCompleteProfileStep() {
        String existingTaxCode = "03123456789999";
        Shop shop = createEditableShop(existingTaxCode);
        SellerOnboarding onboarding = createProfileOnboarding(shop);

        UpdateSellerProfileResult result = service.update(new UpdateSellerProfileCommand(
                userId,
                "Gigabyte Mall",
                "CÔNG TY TNHH MTV ONLYQ",
                null,
                "Super vip",
                null
        ));

        assertEquals(existingTaxCode, shop.getTaxCode());
        assertEquals(existingTaxCode, result.taxCode());
        assertEquals("Gigabyte Mall", shop.getName());
        assertEquals("CÔNG TY TNHH MTV ONLYQ", shop.getBusinessName());
        assertEquals("Super vip", shop.getDescription());
        assertTrue(result.profileCompleted());
        assertEquals(OnboardingStep.KYC, result.currentStep());
        assertEquals(List.of("KYC_DOCUMENT_REQUIRED"), result.blockers());
        assertTrue(onboarding.isProfileCompleted());
        verify(shopRepository, never()).existsByTaxCodeAndIdNot(any(), any());
        verify(shopRepository).saveAndFlush(shop);
    }

    @Test
    void update_shouldUpdateTaxCodeWhenNewValidTaxCodeProvided() {
        Shop shop = createEditableShop("03123456789999");
        createProfileOnboarding(shop);
        when(shopRepository.existsByTaxCodeAndIdNot("0318429081", shop.getId())).thenReturn(false);

        UpdateSellerProfileResult result = service.update(new UpdateSellerProfileCommand(
                userId,
                "Gigabyte Mall",
                "CÔNG TY TNHH MTV ONLYQ",
                "0318-429-081",
                "Mô tả mới",
                null
        ));

        assertEquals("0318429081", shop.getTaxCode());
        assertEquals("0318429081", result.taxCode());
        assertTrue(result.profileCompleted());
        assertEquals(OnboardingStep.KYC, result.currentStep());
        verify(shopRepository).existsByTaxCodeAndIdNot("0318429081", shop.getId());
        verify(shopRepository).saveAndFlush(shop);
    }

    @Test
    void update_shouldPreserveExistingTaxCodeWhenBlankTaxCodeSent() {
        String existingTaxCode = "03123456789999";
        Shop shop = createEditableShop(existingTaxCode);
        createProfileOnboarding(shop);

        UpdateSellerProfileResult result = service.update(new UpdateSellerProfileCommand(
                userId,
                "Gigabyte Mall",
                "CÔNG TY TNHH MTV ONLYQ",
                "   ",
                "Mô tả giữ MST",
                null
        ));

        assertEquals(existingTaxCode, shop.getTaxCode());
        assertEquals(existingTaxCode, result.taxCode());
        assertTrue(result.profileCompleted());
        assertEquals(OnboardingStep.KYC, result.currentStep());
        verify(shopRepository, never()).existsByTaxCodeAndIdNot(any(), any());
        verify(shopRepository).saveAndFlush(shop);
    }

    @Test
    void update_shouldThrowInvalidSellerProfileWhenTaxCodeMissingEverywhere() {
        Shop shop = createEditableShop(null);
        createProfileOnboarding(shop);

        assertThrows(
                InvalidSellerProfileException.class,
                () -> service.update(new UpdateSellerProfileCommand(
                        userId,
                        "Gigabyte Mall",
                        "CÔNG TY TNHH MTV ONLYQ",
                        null,
                        "Thiếu MST",
                        null
                ))
        );
        verify(shopRepository, never()).saveAndFlush(any());
    }

    @Test
    void update_shouldThrowInvalidSellerProfileWhenIncomingTaxCodeHasInvalidFormat() {
        String existingTaxCode = "03123456789999";
        Shop shop = createEditableShop(existingTaxCode);
        createProfileOnboarding(shop);

        assertThrows(
                InvalidSellerProfileException.class,
                () -> service.update(new UpdateSellerProfileCommand(
                        userId,
                        "Gigabyte Mall",
                        "CÔNG TY TNHH MTV ONLYQ",
                        "12345",
                        "MST sai định dạng",
                        null
                ))
        );
        assertEquals(existingTaxCode, shop.getTaxCode());
        verify(shopRepository, never()).saveAndFlush(any());
    }

    @Test
    void update_shouldRejectMaskedTaxCodeAndNotOverwriteExistingValue() {
        String existingTaxCode = "03123456789999";
        Shop shop = createEditableShop(existingTaxCode);
        createProfileOnboarding(shop);

        assertThrows(
                InvalidSellerProfileException.class,
                () -> service.update(new UpdateSellerProfileCommand(
                        userId,
                        "Gigabyte Mall",
                        "CÔNG TY TNHH MTV ONLYQ",
                        "**********9999",
                        "MST đã che",
                        null
                ))
        );
        assertEquals(existingTaxCode, shop.getTaxCode());
        verify(shopRepository, never()).saveAndFlush(any());
    }

    @Test
    void update_shouldThrowWhenNewTaxCodeAlreadyBelongsToAnotherShop() {
        String existingTaxCode = "03123456789999";
        Shop shop = createEditableShop(existingTaxCode);
        createProfileOnboarding(shop);
        when(shopRepository.existsByTaxCodeAndIdNot("0318429081", shop.getId())).thenReturn(true);

        assertThrows(
                TaxCodeAlreadyExistsException.class,
                () -> service.update(new UpdateSellerProfileCommand(
                        userId,
                        "Gigabyte Mall",
                        "CÔNG TY TNHH MTV ONLYQ",
                        "0318429081",
                        "Trùng MST",
                        null
                ))
        );
        assertEquals(existingTaxCode, shop.getTaxCode());
        verify(shopRepository, never()).saveAndFlush(any());
    }

    private Shop createEditableShop(String taxCode) {
        Shop shop = Shop.create(
                owner,
                "Old Name",
                "old-name",
                "OLD BUSINESS",
                taxCode,
                "Old desc"
        );
        when(shopRepository.findByOwnerIdForUpdate(userId)).thenReturn(Optional.of(shop));
        when(userRoleRepository.existsByUser_IdAndRole_RoleKeyAndShop_IdAndRevokedAtIsNull(
                userId,
                RbacKeys.Roles.SELLER,
                shop.getId()
        )).thenReturn(true);
        return shop;
    }

    private SellerOnboarding createProfileOnboarding(Shop shop) {
        SellerOnboarding onboarding = SellerOnboarding.create(shop);
        when(sellerOnboardingRepository.findByShopIdForUpdate(shop.getId()))
                .thenReturn(Optional.of(onboarding));
        return onboarding;
    }
}
