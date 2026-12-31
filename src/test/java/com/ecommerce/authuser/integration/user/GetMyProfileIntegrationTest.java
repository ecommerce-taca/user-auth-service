package com.ecommerce.authuser.integration.user;

import com.ecommerce.authuser.auth.externalidentity.ExternalIdentity;
import com.ecommerce.authuser.auth.externalidentity.ExternalIdentityProvider;
import com.ecommerce.authuser.auth.externalidentity.ExternalIdentityRepository;
import com.ecommerce.authuser.auth.google.GoogleIdTokenVerifier;
import com.ecommerce.authuser.auth.google.GoogleIdentity;
import com.ecommerce.authuser.support.base.BaseIntegrationTest;
import com.ecommerce.authuser.support.builder.UserTestBuilder;
import com.ecommerce.authuser.support.security.TestJwtFactory;
import com.ecommerce.authuser.support.security.TestUserToken;
import com.ecommerce.authuser.user.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GetMyProfileIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExternalIdentityRepository externalIdentityRepository;

    @MockitoBean
    private GoogleIdTokenVerifier googleIdTokenVerifier;

    @Test
    void getMyProfile_unlinkedGmailUser_returnsGoogleLinkedFalseAndPreservesContract() throws Exception {
        String email = "unlinked-" + UUID.randomUUID() + "@gmail.com";
        User user = userRepository.saveAndFlush(
                UserTestBuilder.aUser()
                        .withEmail(email)
                        .withEmailNormalized(email)
                        .withFullName("Unlinked User")
                        .withPhone(null)
                        .build()
        );
        TestUserToken token = TestJwtFactory.createUserToken(user.getId(), List.of("BUYER"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.data.full_name").value("Unlinked User"))
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.email_verified").exists())
                .andExpect(jsonPath("$.data.phone_verified").exists())
                .andExpect(jsonPath("$.data.roles").isArray())
                .andExpect(jsonPath("$.data.status").value(user.getStatus().name()))
                .andExpect(jsonPath("$.data.created_at").exists())
                .andExpect(jsonPath("$.data.updated_at").exists())
                .andExpect(jsonPath("$.data.google_linked").value(false))
                .andExpect(jsonPath("$.data.linked_providers").isArray())
                .andExpect(jsonPath("$.data.linked_providers").isEmpty())
                .andExpect(jsonPath("$.meta.request_id").isNotEmpty());
    }

    @Test
    void getMyProfile_linkedGoogleUser_returnsTrueWithoutLeakingSensitiveFields() throws Exception {
        String email = "linked-" + UUID.randomUUID() + "@example.com";
        String subject = "google-sub-" + UUID.randomUUID();
        String providerEmail = "google-alias-" + UUID.randomUUID() + "@gmail.com";
        User user = userRepository.saveAndFlush(
                UserTestBuilder.aUser()
                        .withEmail(email)
                        .withEmailNormalized(email)
                        .withFullName("Linked User")
                        .withPhone(null)
                        .build()
        );
        externalIdentityRepository.saveAndFlush(
                ExternalIdentity.linkGoogle(user, subject, providerEmail, Instant.now())
        );
        TestUserToken token = TestJwtFactory.createUserToken(user.getId(), List.of("BUYER"));

        String body = mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.google_linked").value(true))
                .andExpect(jsonPath("$.data.linked_providers[0]").value("GOOGLE"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).doesNotContain(subject, providerEmail, "provider_subject", "provider_email", "id_token", "password_hash");
    }

    @Test
    void getMyProfile_reflectsLinkAndRemovalOfExternalIdentity() throws Exception {
        String email = "toggle-" + UUID.randomUUID() + "@example.com";
        String subject = "google-toggle-" + UUID.randomUUID();
        User user = userRepository.saveAndFlush(
                UserTestBuilder.aUser()
                        .withEmail(email)
                        .withEmailNormalized(email)
                        .withFullName("Toggle User")
                        .withPhone(null)
                        .build()
        );
        TestUserToken token = TestJwtFactory.createUserToken(user.getId(), List.of("BUYER"));

        when(googleIdTokenVerifier.verify("valid-google-token"))
                .thenReturn(new GoogleIdentity(subject, email, "Toggle User"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.google_linked").value(false))
                .andExpect(jsonPath("$.data.linked_providers").isEmpty());

        mockMvc.perform(post("/api/v1/auth/identities/google/link")
                        .header("Authorization", "Bearer " + token.value())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "id_token": "valid-google-token" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.linked").value(true));

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.google_linked").value(true))
                .andExpect(jsonPath("$.data.linked_providers[0]").value("GOOGLE"));

        ExternalIdentity identity = externalIdentityRepository
                .findByProviderAndProviderSubject(ExternalIdentityProvider.GOOGLE, subject)
                .orElseThrow();
        externalIdentityRepository.delete(identity);
        externalIdentityRepository.flush();

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + token.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.google_linked").value(false))
                .andExpect(jsonPath("$.data.linked_providers").isEmpty());
    }
}
