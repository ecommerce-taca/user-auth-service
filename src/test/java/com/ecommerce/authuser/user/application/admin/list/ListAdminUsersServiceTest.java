package com.ecommerce.authuser.user.application.admin.list;

import com.ecommerce.authuser.rbac.application.admin.AdminRbacAuthorizationService;
import com.ecommerce.authuser.rbac.exception.AdminRbacPermissionDeniedException;
import com.ecommerce.authuser.rbac.repository.UserRoleRepository;
import com.ecommerce.authuser.user.domain.User;
import com.ecommerce.authuser.user.domain.UserStatus;
import com.ecommerce.authuser.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListAdminUsersServiceTest {

    @Test
    void listUsers_returnsSafeProjectionWithRoles() {
        AdminRbacAuthorizationService auth = mock(AdminRbacAuthorizationService.class);
        UserRepository userRepo = mock(UserRepository.class);
        UserRoleRepository roleRepo = mock(UserRoleRepository.class);
        ListAdminUsersService service = new ListAdminUsersService(auth, userRepo, roleRepo);

        UUID actorId = UUID.randomUUID();
        User u = User.registerBuyer("a@example.com", "a@example.com", "hash-secret", "Alice", "0901234567", "0901234567");
        PageRequest pageable = PageRequest.of(0, 20);
        when(userRepo.findAllForAdmin(eq(UserStatus.ACTIVE), eq("alice"), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(u), pageable, 1));
        when(roleRepo.findActiveRoleKeysByUserIds(List.of(u.getId())))
                .thenReturn(List.<Object[]>of(new Object[]{u.getId(), "BUYER"}));

        ListAdminUsersService.Result result = service.list(actorId, UserStatus.ACTIVE, "  alice  ", 1, 20);

        assertEquals(1, result.total());
        assertEquals(1, result.page());
        assertEquals(1, result.items().size());
        assertEquals("a@example.com", result.items().get(0).email());
        assertEquals("Alice", result.items().get(0).fullName());
        assertEquals(List.of("BUYER"), result.items().get(0).roles());
    }

    @Test
    void listUsers_deniesWithoutUserReadPermission() {
        AdminRbacAuthorizationService auth = mock(AdminRbacAuthorizationService.class);
        UserRepository userRepo = mock(UserRepository.class);
        UserRoleRepository roleRepo = mock(UserRoleRepository.class);
        ListAdminUsersService service = new ListAdminUsersService(auth, userRepo, roleRepo);

        UUID actorId = UUID.randomUUID();
        doThrow(new AdminRbacPermissionDeniedException()).when(auth).requireUserRead(actorId);

        assertThrows(AdminRbacPermissionDeniedException.class, () -> service.list(actorId, null, null, 1, 20));
    }
}
