package com.railcab.franchise.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import com.railcab.franchise.domain.onboarding.OnboardingSettings;

/** {@code franchise.onboarding.enforce} defaults to true and can be switched off. */
class FranchiseOnboardingPropertiesTest {

    private static FranchiseOnboardingProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values)).bindOrCreate("franchise.onboarding", FranchiseOnboardingProperties.class);
    }

    @Test
    void theGateIsOnByDefault() {
        assertThat(bind(Map.of()).toSettings()).isEqualTo(new OnboardingSettings(true));
    }

    @Test
    void theGateCanBeSwitchedOff() {
        assertThat(bind(Map.of("franchise.onboarding.enforce", "false")).toSettings().enforce()).isFalse();
    }
}
