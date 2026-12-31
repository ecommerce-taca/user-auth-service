package com.ecommerce.authuser.outbox.application;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationLinkFactoryTest {

    @Test
    void buildLinks_withProductionPublicBaseUrlAndDefaultPaths_shouldUseProductionDomain() {
        NotificationLinkProperties properties = new NotificationLinkProperties();
        properties.setPublicBaseUrl("https://taca.thanhtanengineer.id.vn");
        NotificationLinkFactory factory = new NotificationLinkFactory(properties);

        Map<String, Object> verifyData = factory.emailVerificationData(
                "Nguyen Van A",
                "verify-token-123",
                Duration.ofMinutes(30)
        );
        Map<String, Object> resetData = factory.passwordResetData(
                "reset-token-456",
                Duration.ofMinutes(15)
        );

        assertThat(verifyData.get("verification_url"))
                .isEqualTo("https://taca.thanhtanengineer.id.vn/verify?t=verify-token-123");
        assertThat(verifyData.get("expires_in_minutes")).isEqualTo(30L);

        assertThat(resetData.get("reset_url"))
                .isEqualTo("https://taca.thanhtanengineer.id.vn/reset-password?t=reset-token-456");
        assertThat(resetData.get("expires_in_minutes")).isEqualTo(15L);

        assertThat(String.valueOf(verifyData.get("verification_url"))).doesNotContain("localhost", "user-auth-service");
        assertThat(String.valueOf(resetData.get("reset_url"))).doesNotContain("localhost", "user-auth-service");
    }

    @Test
    void buildLinks_withConfiguredVerifyEmailPath_shouldUseConfiguredPath() {
        NotificationLinkProperties properties = new NotificationLinkProperties();
        properties.setPublicBaseUrl("https://taca.thanhtanengineer.id.vn");
        properties.setEmailVerificationPath("/verify-email");
        NotificationLinkFactory factory = new NotificationLinkFactory(properties);

        Map<String, Object> verifyData = factory.emailVerificationData(
                "Nguyen Van A",
                "verify-token-789",
                Duration.ofMinutes(30)
        );

        assertThat(verifyData.get("verification_url"))
                .isEqualTo("https://taca.thanhtanengineer.id.vn/verify-email?t=verify-token-789");
    }
}
