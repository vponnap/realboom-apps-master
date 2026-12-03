package com.railcab.franchise.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.franchise.adapter.out.payout.NotEnabledPayoutDisburser;
import com.railcab.franchise.domain.CoreSettings;
import com.railcab.franchise.domain.payout.PayoutDisburser;

/** Wiring: the commercial-model settings and the (not enabled) payout disburser. */
@Configuration
public class CoreSettingsConfig {

    @Bean
    public CoreSettings coreSettings(FranchiseCoreProperties properties, FranchiseCoreProperties.Payout payout) {
        return properties.toSettings(payout.disbursementEnabled());
    }

    @Bean
    public com.railcab.franchise.domain.deal.AgentDealSettings agentDealSettings(AgentDealProperties properties) {
        return properties.toSettings();
    }

    @Bean
    public com.railcab.franchise.domain.commission.CommissionTierSettings commissionTierSettings(CommissionPlaceTypeTierProperties properties) {
        return properties.toSettings();
    }

    @Bean
    public com.railcab.franchise.domain.onboarding.OnboardingSettings onboardingSettings(FranchiseOnboardingProperties properties) {
        return properties.toSettings();
    }

    @Bean
    public com.railcab.franchise.domain.subscription.DriverSubscriptionSettings driverSubscriptionSettings(
            DriverSubscriptionProperties properties, SaleJournalProperties salesJournal) {
        return properties.toSettings(salesJournal.enabled());
    }

    @Bean
    public PayoutDisburser payoutDisburser() {
        return new NotEnabledPayoutDisburser();
    }
}
