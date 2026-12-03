package com.railcab.franchise.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.adapter.in.web.CallerContext;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseSettings;

import jakarta.validation.Validation;

/** Settings: what they turn into, what is refused at start-up, and the callers' profile. */
class ConfigPropertiesTest {

    private static FranchiseProperties properties(String currency, List<String> countries, String portal) {
        return new FranchiseProperties("RBM", 5, "FRANCHISE_OWNER", "FRANCHISE_AGENT", currency, countries, portal, java.time.Duration.ofMinutes(15));
    }

    @Test
    void settingsHaveTheCountriesUpperCasedWithoutDuplicates() {
        FranchiseSettings settings = properties("INR", List.of("in", " IN ", "us"), " https://ops.example.com ").toSettings();

        assertThat(settings.countries()).containsExactly("IN", "US");
        assertThat(settings.portalUrl()).isEqualTo("https://ops.example.com");
        assertThat(settings.ownerRole()).isEqualTo("FRANCHISE_OWNER");
        assertThat(properties("INR", null, "http://x").toSettings().countries()).isEmpty();
    }

    @Test
    void aReservationIsHeldForTheConfiguredTimeAndAMissingOrNonPositiveOneFallsBackToFifteenMinutes() {
        assertThat(properties("INR", List.of(), "http://x").toSettings().reservationTtl()).isEqualTo(Duration.ofMinutes(15));
        FranchiseProperties custom = new FranchiseProperties("RBM", 5, "O", "A", "INR", List.of(), "http://x", Duration.ofMinutes(5));
        assertThat(custom.toSettings().reservationTtl()).isEqualTo(Duration.ofMinutes(5));
        assertThat(new FranchiseProperties("RBM", 5, "O", "A", "INR", List.of(), "http://x", Duration.ZERO).toSettings().reservationTtl()).isEqualTo(Duration.ofMinutes(15));
        assertThat(new FranchiseProperties("RBM", 5, "O", "A", "INR", List.of(), "http://x", null).toSettings().reservationTtl()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void aCurrencyThatIsNotRealStopsTheServiceAtStartUp() {
        assertThatThrownBy(() -> properties("ZZZ", List.of(), "https://x").toSettings()).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("franchise.currency");
    }

    @Test
    void theSettingsAreValidated() {
        var validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validate(properties("INR", List.of("IN"), "https://ops.example.com"))).isEmpty();
        assertThat(validator.validate(properties("inr", List.of("IN"), "https://ops.example.com"))).isNotEmpty();
        assertThat(validator.validate(properties("INR", List.of("India"), "https://ops.example.com"))).isNotEmpty();
        assertThat(validator.validate(properties("INR", List.of("IN"), "ftp://ops.example.com"))).isNotEmpty();
        assertThat(validator.validate(new FranchiseProperties(" ", 2, "O", "A", "INR", List.of(), "http://x", java.time.Duration.ofMinutes(15)))).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void theResilienceProfileFollowsTheProperties() {
        var profile = new ResilienceProperties(1500, 4, 7, 30, 12, 40f, 9000).toProfile();

        assertThat(profile.callTimeout()).isEqualTo(Duration.ofMillis(1500));
        assertThat(profile.maxAttempts()).isEqualTo(4);
        assertThat(profile.maxConcurrentCalls()).isEqualTo(7);
        assertThat(profile.breakerWindowSize()).isEqualTo(30);
        assertThat(profile.breakerMinimumCalls()).isEqualTo(12);
        assertThat(profile.breakerFailureRatePercent()).isEqualTo(40f);
        assertThat(profile.breakerOpenDuration()).isEqualTo(Duration.ofMillis(9000));
    }

    @Test
    void withoutASignedInCallerThereIsNoOrganizationAndNoUser() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        assertThat(CallerContext.userId()).isNull();
        assertThatThrownBy(CallerContext::tenant).isInstanceOf(FranchiseException.class);
    }
}
