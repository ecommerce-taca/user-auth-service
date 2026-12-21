package com.ecommerce.authuser.user.application.admin.list;

import com.ecommerce.authuser.rbac.application.admin.AdminRbacAuthorizationService;
import com.ecommerce.authuser.rbac.repository.UserRoleRepository;
import com.ecommerce.authuser.user.domain.User;
import com.ecommerce.authuser.user.domain.UserStatus;
import com.ecommerce.authuser.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ListAdminUsersService {

    private final AdminRbacAuthorizationService authorizationService;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;

    @Transactional(readOnly = true)
    public Result list(UUID actorUserId, UserStatus status, String q, int page, int size) {
        authorizationService.requireUserRead(actorUserId);

        String normalizedQuery = (q == null || q.isBlank()) ? null : q.strip();
        PageRequest pageable = PageRequest.of(page - 1, size);
        Page<User> resultPage = userRepository.findAllForAdmin(status, normalizedQuery, pageable);

        List<UUID> userIds = resultPage.getContent().stream().map(User::getId).toList();
        Map<UUID, List<String>> rolesByUserId = new LinkedHashMap<>();
        if (!userIds.isEmpty()) {
            List<Object[]> rows = userRoleRepository.findActiveRoleKeysByUserIds(userIds);
            for (Object[] row : rows) {
                UUID uid = (UUID) row[0];
                String roleKey = (String) row[1];
                rolesByUserId.computeIfAbsent(uid, ignored -> new ArrayList<>()).add(roleKey);
            }
        }

        List<Item> items = resultPage.getContent().stream()
                .map(user -> new Item(
                        user.getId(),
                        user.getEmail(),
                        user.getFullName(),
                        user.getPhone(),
                        user.getStatus().name(),
                        user.getEmailVerifiedAt() != null,
                        List.copyOf(rolesByUserId.getOrDefault(user.getId(), List.of())),
                        user.getCreatedAt(),
                        user.getUpdatedAt()
                ))
                .toList();

        int totalPages = resultPage.getTotalPages();
        return new Result(
                items,
                page,
                size,
                resultPage.getTotalElements(),
                totalPages == 0 ? 1 : totalPages
        );
    }

    public record Item(
            UUID id,
            String email,
            String fullName,
            String phone,
            String status,
            boolean emailVerified,
            List<String> roles,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record Result(
            List<Item> items,
            int page,
            int size,
            long total,
            int totalPages
    ) {
    }
}
