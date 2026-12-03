package com.railcab.config.config;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

/**
 * Refuses to start when maker-checker is switched off outside local development. The switch exists only so a
 * developer can run without a Workflow service; it must never silently weaken a real environment.
 */
@Component
public class MakerCheckerStartupGuard {
    private static final Logger log = LoggerFactory.getLogger(MakerCheckerStartupGuard.class);

    private final ConfigServiceProperties properties;
    private final Environment environment;

    public MakerCheckerStartupGuard(ConfigServiceProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @PostConstruct
    void check() {
        if (properties.getMakerChecker().isEnabled()) {
            return;
        }
        Set<String> profiles = Set.of(environment.getActiveProfiles());
        if (!offSwitchAllowed(profiles)) {
            throw new IllegalStateException("railcab.config.maker-checker.enabled=false is only allowed when the active "
                    + "profiles are limited to local/dev/test (plus postgres/mongo/vault); active=" + profiles);
        }
        log.warn("config.maker-checker.DISABLED HIGH risk settings apply immediately (profiles={})", profiles);
    }

    /** True when at least one local profile is active and no profile outside local/neutral is. */
    public static boolean offSwitchAllowed(Set<String> activeProfiles) {
        boolean local = activeProfiles.stream().anyMatch(BootstrapConstants.LOCAL_PROFILES::contains);
        boolean foreign = activeProfiles.stream()
                .anyMatch(p -> !BootstrapConstants.LOCAL_PROFILES.contains(p) && !BootstrapConstants.NEUTRAL_PROFILES.contains(p));
        return local && !foreign;
    }
}
