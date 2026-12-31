package com.ecommerce.authuser.user.application.profile;

import com.ecommerce.authuser.auth.externalidentity.ExternalIdentityProvider;
import com.ecommerce.authuser.auth.externalidentity.ExternalIdentityRepository;
import com.ecommerce.authuser.rbac.repository.UserRoleRepository;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.user.domain.User;
import com.ecommerce.authuser.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetMyProfileServiceTest {

    @Test
    void get_unlinkedGmailUserWithNoPassword_shouldReturnGoogleLinkedFalseAndEmptyProviders() {
        UserRepository userRepository = mock(UserRepository.class);
        UserRoleRepository userRoleRepository = mock(UserRoleRepository.class);
        ShopRepository shopRepository = mock(ShopRepository.class);
        ExternalIdentityRepository externalIdentityRepository = mock(ExternalIdentityRepository.class);

        User user = User.registerBuyer(
                "user@gmail.com",
                "user@gmail.com",
                null,
                "Gmail User",
                null,
                null
        );

        when(userRepository.findByIdAndDeletedAtIsNull(user.getId())).thenReturn(Optional.of(user));
        when(userRoleRepository.findAllByUser_IdAndRevokedAtIsNull(user.getId())).thenReturn(List.of());
        when(shopRepository.findFirstByOwner_IdAndDeletedAtIsNullOrderByCreatedAtDesc(user.getId()))
                .thenReturn(Optional.empty());
        when(externalIdentityRepository.findDistinctProvidersByUserId(user.getId()))
                .thenReturn(List.of());

        GetMyProfileService service = new GetMyProfileService(
                userRepository,
                userRoleRepository,
                shopRepository,
                externalIdentityRepository
        );

        GetMyProfileResult result = service.get(user.getId());

        assertThat(result.googleLinked()).isFalse();
        assertThat(result.linkedProviders()).isEmpty();
    }

    @Test
    void get_linkedGoogleUser_shouldReturnGoogleLinkedTrueAndGoogleProvider() {
        UserRepository userRepository = mock(UserRepository.class);
        UserRoleRepository userRoleRepository = mock(UserRoleRepository.class);
        ShopRepository shopRepository = mock(ShopRepository.class);
        ExternalIdentityRepository externalIdentityRepository = mock(ExternalIdentityRepository.class);

        User user = User.registerBuyer(
                "linked@company.vn",
                "linked@company.vn",
                "hashed-password",
                "Linked User",
                null,
                null
        );

        when(userRepository.findByIdAndDeletedAtIsNull(user.getId())).thenReturn(Optional.of(user));
        when(userRoleRepository.findAllByUser_IdAndRevokedAtIsNull(user.getId())).thenReturn(List.of());
        when(shopRepository.findFirstByOwner_IdAndDeletedAtIsNullOrderByCreatedAtDesc(user.getId()))
                .thenReturn(Optional.empty());
        when(externalIdentityRepository.findDistinctProvidersByUserId(user.getId()))
                .thenReturn(List.of(ExternalIdentityProvider.GOOGLE));

        GetMyProfileService service = new GetMyProfileService(
                userRepository,
                userRoleRepository,
                shopRepository,
                externalIdentityRepository
        );

        GetMyProfileResult result = service.get(user.getId());

        assertThat(result.googleLinked()).isTrue();
        assertThat(result.linkedProviders()).containsExactly("GOOGLE");
    }
}
