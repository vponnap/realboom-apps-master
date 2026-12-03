package com.rider.onboardingservice.config;

import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * Refuses to start when a required secret is blank, too short, or still a known placeholder, unless
 * a local/dev/test profile is active. The failure names the offending property and never its value.
 */
@Component
public class StartupSecretsValidator {
    private final Environment environment;

    public StartupSecretsValidator(Environment environment) {
        this.environment = environment;
    }

    /** Runs the check at startup. */
    @PostConstruct
    void check() {
        validate(environment::getProperty, Arrays.asList(environment.getActiveProfiles()));
    }

    /**
     * @param lookup resolves a property name to its value (null when absent)
     * @param activeProfiles the active Spring profiles
     * @throws IllegalStateException naming every invalid property (never its value)
     */
    static void validate(Function<String, String> lookup, Collection<String> activeProfiles) {
        if (activeProfiles.stream().anyMatch(SecretsValidationConstants.RELAXED_PROFILES::contains)) {
            return;
        }
        List<String> problems = new ArrayList<>();
        for (String property : SecretsValidationConstants.STRONG_SECRET_PROPERTIES) {
            String value = lookup.apply(property);
            if (isBlank(value)) {
                problems.add(property + " is not set");
            } else if (value.getBytes(StandardCharsets.UTF_8).length < SecretsValidationConstants.MIN_SECRET_BYTES) {
                problems.add(property + " is shorter than " + SecretsValidationConstants.MIN_SECRET_BYTES + " bytes");
            } else if (isPlaceholder(value)) {
                problems.add(property + " is a known placeholder value");
            }
        }
        for (String property : SecretsValidationConstants.NON_BLANK_SECRET_PROPERTIES) {
            String value = lookup.apply(property);
            if (isBlank(value)) {
                problems.add(property + " is not set");
            } else if (isPlaceholder(value)) {
                problems.add(property + " is a known placeholder value");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Refusing to start Rider_OnboardingService: insecure secret configuration ("
                    + String.join("; ", problems)
                    + "). Provide real values through the environment; placeholders are only accepted under the "
                    + SecretsValidationConstants.RELAXED_PROFILES + " profiles.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean isPlaceholder(String value) {
        String trimmed = value.trim();
        String lower = trimmed.toLowerCase();
        return SecretsValidationConstants.KNOWN_PLACEHOLDERS.contains(trimmed)
                || SecretsValidationConstants.PLACEHOLDER_MARKERS.stream().anyMatch(lower::contains);
    }
}
