package com.ecommerce.authuser.auth.google;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NimbusGoogleIdTokenVerifierTest {

    private static final String WEB_CLIENT_ID = "web-client.apps.googleusercontent.com";
    private static final String MOBILE_CLIENT_ID = "mobile-client.apps.googleusercontent.com";
    private static final String OTHER_CLIENT_ID = "other-client.apps.googleusercontent.com";

    private HttpServer jwksServer;
    private String jwkSetUri;
    private RSAKey rsaKey;
    private RSAKey wrongRsaKey;

    @BeforeEach
    void setUp() throws Exception {
        rsaKey = new RSAKeyGenerator(2048).keyID("test-key-1").generate();
        wrongRsaKey = new RSAKeyGenerator(2048).keyID("test-key-1").generate();
        String jwksJson = new JWKSet(rsaKey.toPublicJWK()).toString();
        byte[] responseBytes = jwksJson.getBytes(StandardCharsets.UTF_8);

        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/certs", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        });
        jwksServer.start();
        jwkSetUri = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/certs";
    }

    @AfterEach
    void tearDown() {
        if (jwksServer != null) {
            jwksServer.stop(0);
        }
    }

    @Test
    void propertyBinding_shouldParseCommaSeparatedWebAndMobileClientIds() {
        var source = new MapConfigurationPropertySource(Map.of(
                "auth.google.allowed-client-ids",
                " " + WEB_CLIENT_ID + " , " + MOBILE_CLIENT_ID + " , " + WEB_CLIENT_ID + " , ",
                "auth.google.jwk-set-uri", jwkSetUri
        ));
        GoogleIdTokenProperties properties = new Binder(source)
                .bind("auth.google", GoogleIdTokenProperties.class)
                .get();

        assertThat(properties.resolvedAllowedClientIds())
                .containsExactly(WEB_CLIENT_ID, MOBILE_CLIENT_ID);
    }

    @Test
    void verify_shouldAcceptValidWebAndMobileClientIds() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );

        GoogleIdentity webIdentity = verifier.verify(signToken(
                rsaKey, "https://accounts.google.com", WEB_CLIENT_ID, true, Instant.now().plusSeconds(300)));
        GoogleIdentity mobileIdentity = verifier.verify(signToken(
                rsaKey, "accounts.google.com", MOBILE_CLIENT_ID, true, Instant.now().plusSeconds(300)));

        assertThat(webIdentity.subject()).isEqualTo("google-sub-123");
        assertThat(webIdentity.email()).isEqualTo("user@example.com");
        assertThat(mobileIdentity.subject()).isEqualTo("google-sub-123");
        assertThat(mobileIdentity.email()).isEqualTo("user@example.com");
    }

    @Test
    void verify_shouldRejectUnknownAudience() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );
        String token = signToken(
                rsaKey, "https://accounts.google.com", OTHER_CLIENT_ID, true, Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOf(InvalidGoogleIdTokenException.class);
    }

    @Test
    void verify_shouldRejectMissingAudienceWithoutNpe() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );
        String token = signToken(
                rsaKey, "https://accounts.google.com", null, true, Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOf(InvalidGoogleIdTokenException.class);
    }

    @Test
    void verify_shouldRejectInvalidSignature() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );
        String token = signToken(
                wrongRsaKey, "https://accounts.google.com", WEB_CLIENT_ID, true, Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOf(InvalidGoogleIdTokenException.class);
    }

    @Test
    void verify_shouldRejectInvalidIssuer() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );
        String token = signToken(
                rsaKey, "https://evil.example.com", WEB_CLIENT_ID, true, Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOf(InvalidGoogleIdTokenException.class);
    }

    @Test
    void verify_shouldRejectExpiredToken() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );
        String token = signToken(
                rsaKey, "https://accounts.google.com", WEB_CLIENT_ID, true, Instant.now().minusSeconds(600));

        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOf(InvalidGoogleIdTokenException.class);
    }

    @Test
    void verify_shouldRejectUnverifiedEmail() throws Exception {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of(WEB_CLIENT_ID, MOBILE_CLIENT_ID))
        );
        String token = signToken(
                rsaKey, "https://accounts.google.com", MOBILE_CLIENT_ID, false, Instant.now().plusSeconds(300));

        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOf(InvalidGoogleIdTokenException.class);
    }

    @Test
    void verify_shouldFailUnavailableWhenAllowedClientIdsEmpty() {
        NimbusGoogleIdTokenVerifier verifier = new NimbusGoogleIdTokenVerifier(
                propertiesWithClients(List.of())
        );

        assertThatThrownBy(() -> verifier.verify("some.jwt.token"))
                .isInstanceOf(GoogleSigninUnavailableException.class);
    }

    private GoogleIdTokenProperties propertiesWithClients(List<String> clientIds) {
        return new GoogleIdTokenProperties(clientIds, jwkSetUri, null, null, null, true);
    }

    private String signToken(
            RSAKey signingKey,
            String issuer,
            String audience,
            boolean emailVerified,
            Instant expiresAt
    ) throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("google-sub-123")
                .claim("email", "user@example.com")
                .claim("email_verified", emailVerified)
                .claim("name", "Test User")
                .issueTime(Date.from(expiresAt.minusSeconds(300)))
                .expirationTime(Date.from(expiresAt));
        if (audience != null) {
            claims.audience(audience);
        }

        SignedJWT signedJWT = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(signingKey.getKeyID()).build(),
                claims.build()
        );
        signedJWT.sign(new RSASSASigner(signingKey));
        return signedJWT.serialize();
    }
}
