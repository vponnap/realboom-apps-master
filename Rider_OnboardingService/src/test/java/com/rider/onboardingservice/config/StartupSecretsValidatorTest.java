package com.rider.onboardingservice.config;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartupSecretsValidatorTest {
    private static final String STRONG = "Xk9fQ2vLmP7rT4wZ8bN1cD6hJ3sA5yUe-prodgrade";
    private static final String PLACEHOLDER = "rider-admin-super-secret-key-change-in-production-min-256bit";

    private Map<String, String> validSecrets() {
        Map<String, String> values = new HashMap<>();
        for (String property : SecretsValidationConstants.STRONG_SECRET_PROPERTIES) {
            values.put(property, STRONG);
        }
        for (String property : SecretsValidationConstants.NON_BLANK_SECRET_PROPERTIES) {
            values.put(property, "s3cr3t-db-pass");
        }
        return values;
    }

    private void run(Map<String, String> values, String... profiles) {
        StartupSecretsValidator.validate(values::get, List.of(profiles));
    }

    @Test
    void strongSecretsPassInProduction() {
        assertThatCode(() -> run(validSecrets(), "prod")).doesNotThrowAnyException();
    }

    @Test
    void missingOrBlankSecretFailsAndNamesThePropertyOnly() {
        String property = SecretsValidationConstants.STRONG_SECRET_PROPERTIES.get(0);
        Map<String, String> values = validSecrets();
        values.put(property, "   ");
        assertThatThrownBy(() -> run(values, "prod"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(property);
        values.remove(property);
        assertThatThrownBy(() -> run(values, "prod")).hasMessageContaining(property);
    }

    @Test
    void shortSecretFails() {
        String property = SecretsValidationConstants.STRONG_SECRET_PROPERTIES.get(0);
        Map<String, String> values = validSecrets();
        values.put(property, "short-secret");
        assertThatThrownBy(() -> run(values, "staging"))
                .hasMessageContaining(property).hasMessageNotContaining("short-secret");
    }

    @Test
    void knownPlaceholderFailsEvenWhenLongEnough() {
        String property = SecretsValidationConstants.STRONG_SECRET_PROPERTIES.get(0);
        Map<String, String> values = validSecrets();
        values.put(property, PLACEHOLDER);
        assertThatThrownBy(() -> run(values, "prod")).hasMessageContaining(property);
        values.put(property, "dev-only-something-long-enough-for-32-bytes-xx");
        assertThatThrownBy(() -> run(values, "prod")).hasMessageContaining(property);
    }

    @Test
    void errorMessageNeverContainsTheSecretValue() {
        Map<String, String> values = validSecrets();
        values.put(SecretsValidationConstants.STRONG_SECRET_PROPERTIES.get(0), PLACEHOLDER);
        assertThatThrownBy(() -> run(values, "prod")).hasMessageNotContaining(PLACEHOLDER);
    }

    @Test
    void relaxedProfilesAllowPlaceholdersAndMissingValues() {
        Map<String, String> values = new HashMap<>();
        for (String profile : SecretsValidationConstants.RELAXED_PROFILES) {
            assertThatCode(() -> run(values, profile)).doesNotThrowAnyException();
        }
        assertThat(values).isEmpty();
    }

    @Test
    void noActiveProfileIsTreatedAsProduction() {
        assertThatThrownBy(() -> run(new HashMap<>())).isInstanceOf(IllegalStateException.class);
    }
}
