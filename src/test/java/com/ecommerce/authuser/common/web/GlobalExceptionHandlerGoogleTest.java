package com.ecommerce.authuser.common.web;

import com.ecommerce.authuser.auth.application.google.GoogleAccountLinkRequiredException;
import com.ecommerce.authuser.auth.application.google.GoogleIdentityAlreadyLinkedException;
import com.ecommerce.authuser.auth.google.GoogleSigninUnavailableException;
import com.ecommerce.authuser.auth.google.InvalidGoogleIdTokenException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerGoogleTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void googleErrorsReturnReadableVietnameseMessages() {
        assertError(handler.handleInvalidGoogleIdToken(new InvalidGoogleIdTokenException()),
                HttpStatus.UNAUTHORIZED, "AUTH_GOOGLE_TOKEN_INVALID", "Google ID token không hợp lệ.");
        assertError(handler.handleGoogleSigninUnavailable(new GoogleSigninUnavailableException()),
                HttpStatus.SERVICE_UNAVAILABLE, "AUTH_GOOGLE_UNAVAILABLE", "Đăng nhập Google chưa được cấu hình.");
        assertError(handler.handleGoogleAccountLinkRequired(new GoogleAccountLinkRequiredException()),
                HttpStatus.CONFLICT, "AUTH_GOOGLE_LINK_REQUIRED",
                "Tài khoản có email này cần được liên kết Google sau khi đăng nhập.");
        assertError(handler.handleGoogleIdentityAlreadyLinked(new GoogleIdentityAlreadyLinkedException()),
                HttpStatus.CONFLICT, "AUTH_GOOGLE_IDENTITY_LINKED",
                "Tài khoản Google đã được liên kết với người dùng khác.");
    }

    private static void assertError(ResponseEntity<ApiErrorResponse> response,
                                    HttpStatus status, String code, String message) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().error().code()).isEqualTo(code);
        assertThat(response.getBody().error().message()).isEqualTo(message);
    }
}
