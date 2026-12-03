package com.railcab.franchise.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.RoundingMode;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import com.railcab.franchise.adapter.out.payout.NotEnabledPayoutDisburser;
import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.CommissionTierSettings;
import com.railcab.franchise.domain.commission.PlaceTypeTierMode;
import com.railcab.franchise.domain.payout.PayoutDisburser;
import com.railcab.franchise.domain.payout.PayoutRequest;
import com.railcab.franchise.domain.payout.PayoutStatus;

/** The safe defaults of the commercial model, their validation, and the payout switch. */
class CoreSettingsTest {

    @Configuration
    @EnableConfigurationProperties({FranchiseCoreProperties.class, FranchiseCoreProperties.Payout.class})
    static class Props {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Props.class);

    @Test
    void withNothingConfiguredTheSafeDefaultsApply() {
        runner.run(context -> {
            CoreSettings settings = context.getBean(FranchiseCoreProperties.class).toSettings(context.getBean(FranchiseCoreProperties.Payout.class).disbursementEnabled());

            assertThat(settings.rewardOption()).isEqualTo("A_DAILY_POOL");
            assertThat(settings.unearnedCashbackParty()).isEqualTo(CommissionParty.PLATFORM);
            assertThat(settings.exclusiveTerritory()).isFalse();
            assertThat(settings.referralDefaultBasisPoints()).isZero();
            assertThat(settings.insufficientBalance()).isEqualTo("BLOCK_GO_ONLINE");
            assertThat(settings.agentCapDefault()).isEqualTo(20);
            assertThat(settings.defaultGstRateBp()).isEqualTo(1800);
            assertThat(settings.defaultRounding()).isEqualTo(RoundingMode.HALF_UP);
            assertThat(settings.agentShareMinBp()).isEqualTo(1000);
            assertThat(settings.agentShareMaxBp()).isEqualTo(2000);
            assertThat(settings.disbursementEnabled()).isFalse();
        });
    }

    @Test
    void everyDefaultCanBeChangedByConfiguration() {
        runner.withPropertyValues("franchise.core.reward-option=B_PERCENT_OF_FARE", "franchise.core.unearned-cashback-party=OWNER", "franchise.core.exclusive-territory=true",
                "franchise.core.referral-default-basis-points=250", "franchise.core.insufficient-balance=ALLOW_CAPPED_DUE", "franchise.core.agent-cap-default=35",
                "franchise.core.default-gst-rate-bp=1200", "franchise.core.default-rounding=DOWN", "franchise.core.agent-share-min-bp=500",
                "franchise.core.agent-share-max-bp=2500", "franchise.payout.disbursement-enabled=true").run(context -> {
            CoreSettings settings = context.getBean(FranchiseCoreProperties.class).toSettings(context.getBean(FranchiseCoreProperties.Payout.class).disbursementEnabled());

            assertThat(settings).isEqualTo(new CoreSettings("B_PERCENT_OF_FARE", CommissionParty.OWNER, true, 250, "ALLOW_CAPPED_DUE", 35, 1200, RoundingMode.DOWN, 500, 2500, true));
        });
    }

    @Test
    void badValuesStopTheServiceAtStartUp() {
        runner.withPropertyValues("franchise.core.reward-option=C").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("franchise.core.default-gst-rate-bp=0").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("franchise.core.agent-cap-default=0").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("franchise.core.insufficient-balance=SHRUG").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("franchise.core.agent-share-min-bp=3000", "franchise.core.agent-share-max-bp=2000").run(context ->
                assertThatThrownBy(() -> context.getBean(FranchiseCoreProperties.class).toSettings(false)).isInstanceOf(IllegalArgumentException.class));
        runner.withPropertyValues("franchise.core.default-rounding=UNNECESSARY").run(context ->
                assertThatThrownBy(() -> context.getBean(FranchiseCoreProperties.class).toSettings(false)).isInstanceOf(IllegalArgumentException.class));
        runner.withPropertyValues("franchise.core.unearned-cashback-party=TAX").run(context ->
                assertThatThrownBy(() -> context.getBean(FranchiseCoreProperties.class).toSettings(false)).isInstanceOf(IllegalArgumentException.class));
    }

    @Test
    void thePlaceTypeTierDefaultsToShadowAndCanBeSwitchedOffOrOn() {
        var tierRunner = new ApplicationContextRunner().withUserConfiguration(TierProps.class);
        tierRunner.run(context -> assertThat(context.getBean(CommissionPlaceTypeTierProperties.class).toSettings().mode()).isEqualTo(PlaceTypeTierMode.SHADOW));
        tierRunner.withPropertyValues("franchise.commission.place-type-tier.mode=OFF").run(context ->
                assertThat(context.getBean(CommissionPlaceTypeTierProperties.class).toSettings().mode()).isEqualTo(PlaceTypeTierMode.OFF));
        tierRunner.withPropertyValues("franchise.commission.place-type-tier.mode=on").run(context ->
                assertThat(context.getBean(CommissionPlaceTypeTierProperties.class).toSettings().mode()).isEqualTo(PlaceTypeTierMode.ON));
        tierRunner.withPropertyValues("franchise.commission.place-type-tier.mode=MAYBE").run(context -> assertThat(context).hasFailed());
        assertThat(new CommissionTierSettings(null).mode()).isEqualTo(PlaceTypeTierMode.OFF);
        assertThat(PlaceTypeTierMode.OFF.looksUpTier()).isFalse();
        assertThat(PlaceTypeTierMode.SHADOW.looksUpTier()).isTrue();
        assertThat(PlaceTypeTierMode.SHADOW.appliesTier()).isFalse();
        assertThat(PlaceTypeTierMode.ON.appliesTier()).isTrue();
        assertThat(new CoreSettingsConfig().commissionTierSettings(new CommissionPlaceTypeTierProperties(PlaceTypeTierMode.ON)).mode()).isEqualTo(PlaceTypeTierMode.ON);
    }

    @Configuration
    @EnableConfigurationProperties(CommissionPlaceTypeTierProperties.class)
    static class TierProps {
    }

    @Test
    void theOnlyDisburserSaysNotEnabledAndWiringExposesIt() {
        PayoutRequest request = new PayoutRequest("p1", "org-a", "f1", CommissionParty.OWNER, "u1", java.math.BigDecimal.TEN, "INR", java.math.BigDecimal.ZERO,
                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, java.math.BigDecimal.TEN, PayoutStatus.APPROVED, "u1", "a1", null, null, null, null, null, null,
                java.time.Instant.EPOCH, 1);

        assertThat(new NotEnabledPayoutDisburser().disburse(request)).isEqualTo(PayoutDisburser.Outcome.NOT_ENABLED);
        assertThat(new CoreSettingsConfig().payoutDisburser()).isInstanceOf(NotEnabledPayoutDisburser.class);
        runner.run(context -> assertThat(new CoreSettingsConfig().coreSettings(context.getBean(FranchiseCoreProperties.class), context.getBean(FranchiseCoreProperties.Payout.class))
                .disbursementEnabled()).isFalse());
        assertThat(Set.of(PayoutDisburser.Outcome.values())).contains(PayoutDisburser.Outcome.SUBMITTED);
    }
}
