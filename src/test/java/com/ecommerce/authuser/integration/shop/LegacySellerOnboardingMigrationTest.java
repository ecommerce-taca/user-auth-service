package com.ecommerce.authuser.integration.shop;

import com.ecommerce.authuser.shop.domain.KycStatus;
import com.ecommerce.authuser.shop.domain.OnboardingStep;
import com.ecommerce.authuser.shop.domain.SellerOnboarding;
import com.ecommerce.authuser.shop.domain.Shop;
import com.ecommerce.authuser.shop.repository.SellerOnboardingRepository;
import com.ecommerce.authuser.shop.repository.ShopRepository;
import com.ecommerce.authuser.support.base.BaseIntegrationTest;
import com.ecommerce.authuser.support.builder.ShopTestBuilder;
import com.ecommerce.authuser.support.builder.UserTestBuilder;
import com.ecommerce.authuser.user.domain.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LegacySellerOnboardingMigrationTest extends BaseIntegrationTest {
    @Autowired private ShopRepository shops;
    @Autowired private SellerOnboardingRepository onboarding;
    @Autowired private DataSource dataSource;

    @Test
    void restoresOnlyMissingRowsAndPreservesExistingProgress() throws SQLException {
        Shop approved = createShop();
        approved.applyKycDecision(KycStatus.APPROVED);
        shops.saveAndFlush(approved);
        Shop draft = createShop();
        Shop existing = createShop();
        SellerOnboarding original = onboarding.saveAndFlush(SellerOnboarding.create(existing));
        original.completeProfileStep();
        onboarding.flush();

        runMigration();
        runMigration();

        SellerOnboarding restored = onboarding.findByShop_Id(approved.getId()).orElseThrow();
        assertThat(restored.isProfileCompleted()).isTrue();
        assertThat(restored.isKycCompleted()).isTrue();
        assertThat(restored.isWarehouseCompleted()).isFalse();
        assertThat(restored.isBankCompleted()).isFalse();
        assertThat(restored.isFirstProductCompleted()).isFalse();
        assertThat(restored.getCurrentStep()).isEqualTo(OnboardingStep.WAREHOUSE);
        assertThat(onboarding.findByShop_Id(draft.getId()).orElseThrow().getCurrentStep())
                .isEqualTo(OnboardingStep.PROFILE);
        assertThat(onboarding.findByShop_Id(existing.getId()).orElseThrow().getCurrentStep())
                .isEqualTo(OnboardingStep.KYC);
    }

    private Shop createShop() {
        String unique = UUID.randomUUID().toString();
        User owner = userRepository.saveAndFlush(UserTestBuilder.aUser()
                .withEmail("legacy-" + unique + "@test.com").build());
        return shops.saveAndFlush(ShopTestBuilder.forOwner(owner).withSlug("legacy-" + unique).build());
    }

    private void runMigration() throws SQLException {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try {
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V027__backfill_missing_seller_onboarding.sql"));
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }
}
