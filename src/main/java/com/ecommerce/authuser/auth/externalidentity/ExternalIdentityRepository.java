package com.ecommerce.authuser.auth.externalidentity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExternalIdentityRepository extends JpaRepository<ExternalIdentity, UUID> {

    Optional<ExternalIdentity> findByProviderAndProviderSubject(
            ExternalIdentityProvider provider,
            String providerSubject
    );

    @Query("select distinct e.provider from ExternalIdentity e where e.user.id = :userId")
    List<ExternalIdentityProvider> findDistinctProvidersByUserId(@Param("userId") UUID userId);
}
