package com.ecommerce.authuser.common.web;

import com.ecommerce.authuser.auth.application.google.GoogleAccountLinkRequiredException;
import com.ecommerce.authuser.auth.application.google.GoogleIdentityAlreadyLinkedException;
import com.ecommerce.authuser.auth.google.GoogleSigninUnavailableException;
import com.ecommerce.authuser.auth.google.InvalidGoogleIdTokenException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerGoogleOAuthTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void googleOAuthHandlers_shouldReturnExactUtf8VietnameseMessagesWithoutMojibake() {
        List<AssertionCase> cases = List.of(
                new AssertionCase(
                        handler.handleInvalidGoogleIdToken(new InvalidGoogleIdTokenException()),
                        HttpStatus.UNAUTHORIZED,
                        "AUTH_GOOGLE_TOKEN_INVALID",
                        "Google ID token không hợp lệ."
                ),
                new AssertionCase(
                        handler.handleGoogleSigninUnavailable(new GoogleSigninUnavailableException()),
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "AUTH_GOOGLE_UNAVAILABLE",
                        "Đăng nhập Google chưa được cấu hình."
                ),
                new AssertionCase(
                        handler.handleGoogleAccountLinkRequired(new GoogleAccountLinkRequiredException()),
                        HttpStatus.CONFLICT,
                        "AUTH_GOOGLE_LINK_REQUIRED",
                        "Tài khoản có email này cần được liên kết Google sau khi đăng nhập."
                ),
                new AssertionCase(
                        handler.handleGoogleIdentityAlreadyLinked(new GoogleIdentityAlreadyLinkedException()),
                        HttpStatus.CONFLICT,
                        "AUTH_GOOGLE_IDENTITY_LINKED",
                        "Tài khoản Google đã được liên kết với người dùng khác."
                )
        );

        for (AssertionCase c : cases) {
            assertThat(c.response().getStatusCode()).isEqualTo(c.expectedStatus());
            assertThat(c.response().getBody()).isNotNull();
            assertThat(c.response().getBody().error().code()).isEqualTo(c.expectedCode());
            assertThat(c.response().getBody().error().message()).isEqualTo(c.expectedMessage());
            assertThat(c.response().getBody().error().message()).doesNotContain("Ã", "Ä", "Æ", "á»", "áº");
            assertThat(c.response().getBody().error().traceId()).isNotBlank();
        }
    }

    @Test
    void googleOAuthHttpResponses_shouldSerializeUtf8JsonConsistently() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new FailingGoogleController())
                .setControllerAdvice(handler)
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();

        verifyHttpError(mockMvc, "/test/google/invalid", 401,
                "AUTH_GOOGLE_TOKEN_INVALID", "Google ID token không hợp lệ.");
        verifyHttpError(mockMvc, "/test/google/unavailable", 503,
                "AUTH_GOOGLE_UNAVAILABLE", "Đăng nhập Google chưa được cấu hình.");
        verifyHttpError(mockMvc, "/test/google/link-required", 409,
                "AUTH_GOOGLE_LINK_REQUIRED", "Tài khoản có email này cần được liên kết Google sau khi đăng nhập.");
        verifyHttpError(mockMvc, "/test/google/already-linked", 409,
                "AUTH_GOOGLE_IDENTITY_LINKED", "Tài khoản Google đã được liên kết với người dùng khác.");
    }

    private void verifyHttpError(
            MockMvc mockMvc,
            String path,
            int expectedStatus,
            String expectedCode,
            String expectedMessage
    ) throws Exception {
        byte[] rawBytes = mockMvc.perform(get(path))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.error.code").value(expectedCode))
                .andExpect(jsonPath("$.error.message").value(expectedMessage))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        String utf8Body = new String(rawBytes, StandardCharsets.UTF_8);
        assertThat(utf8Body).contains(expectedMessage);
        assertThat(utf8Body).doesNotContain("Ã", "Ä", "Æ", "á»", "áº");
    }

    @RestController
    static class FailingGoogleController {
        @GetMapping("/test/google/invalid")
        void invalid() {
            throw new InvalidGoogleIdTokenException();
        }

        @GetMapping("/test/google/unavailable")
        void unavailable() {
            throw new GoogleSigninUnavailableException();
        }

        @GetMapping("/test/google/link-required")
        void linkRequired() {
            throw new GoogleAccountLinkRequiredException();
        }

        @GetMapping("/test/google/already-linked")
        void alreadyLinked() {
            throw new GoogleIdentityAlreadyLinkedException();
        }
    }

    private record AssertionCase(
            ResponseEntity<ApiErrorResponse> response,
            HttpStatus expectedStatus,
            String expectedCode,
            String expectedMessage
    ) {
    }
}
