package com.ecommerce.authuser.user.web.admin.list;

import com.ecommerce.authuser.common.web.RequestIdResolver;
import com.ecommerce.authuser.rbac.exception.AdminRbacPermissionDeniedException;
import com.ecommerce.authuser.user.application.admin.list.ListAdminUsersService;
import com.ecommerce.authuser.user.domain.UserStatus;
import com.ecommerce.authuser.user.exception.admin.InvalidAdminUserStatusRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
public class AdminUsersListController {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;

    private final ListAdminUsersService listAdminUsersService;

    @GetMapping
    public ResponseEntity<AdminUsersListResponse> listUsers(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "size", required = false) String size,
            @RequestHeader(name = "X-Request-ID", required = false) String requestId
    ) {
        UUID actorUserId = parseActorUserId(jwt);
        UserStatus parsedStatus = parseStatus(status);
        int parsedPage = parsePositiveInt(page, DEFAULT_PAGE, Integer.MAX_VALUE);
        int parsedSize = parsePositiveInt(size, DEFAULT_SIZE, 100);
        String parsedSearch = parseSearch(q);

        ListAdminUsersService.Result result =
                listAdminUsersService.list(actorUserId, parsedStatus, parsedSearch, parsedPage, parsedSize);

        return ResponseEntity.ok(new AdminUsersListResponse(
                result.items().stream()
                        .map(item -> new AdminUsersListResponse.Item(
                                item.id(),
                                item.email(),
                                item.fullName(),
                                item.phone(),
                                item.status(),
                                item.emailVerified(),
                                item.roles(),
                                item.createdAt(),
                                item.updatedAt()
                        ))
                        .toList(),
                new AdminUsersListResponse.Meta(
                        result.page(),
                        result.size(),
                        result.total(),
                        result.totalPages(),
                        RequestIdResolver.resolve(requestId)
                )
        ));
    }

    private UUID parseActorUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw new AdminRbacPermissionDeniedException();
        }
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            throw new AdminRbacPermissionDeniedException();
        }
    }

    private UserStatus parseStatus(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value.strip())) {
            return null;
        }
        try {
            return UserStatus.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidAdminUserStatusRequestException();
        }
    }

    private int parsePositiveInt(String value, int defaultValue, int maxValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(value.strip());
            if (parsed < 1 || parsed > maxValue) {
                throw new InvalidAdminUserStatusRequestException();
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new InvalidAdminUserStatusRequestException();
        }
    }

    private String parseSearch(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) > 120) {
            throw new InvalidAdminUserStatusRequestException();
        }
        return normalized;
    }
}
