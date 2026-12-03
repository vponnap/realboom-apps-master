package com.railcab.franchise.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** The published dev placeholders are only ever acceptable under the dev profile. */
class DevSecretsGuardTest {
    private static final String DEV_JWT = "dev-only-franchise-jwt-secret-change-me-32b!";
    private static final String DEV_TOKEN = "local-rider-service-token";
    private static final String REAL = "a-real-secret-that-only-the-deployment-knows";

    private static MockEnvironment env(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    @Test
    void theKnownPlaceholdersAreRefusedWithoutTheDevProfileInAnyOtherProfileOrNone() {
        assertThatThrownBy(() -> new DevSecretsGuard(env("prod"), DEV_JWT, REAL)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> new DevSecretsGuard(env("prod", "vault"), REAL, DEV_TOKEN)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new DevSecretsGuard(env(), DEV_JWT, DEV_TOKEN)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void realSecretsAreAcceptedEverywhereAndThePlaceholdersUnderTheDevProfile() {
        assertThatCode(() -> new DevSecretsGuard(env("prod"), REAL, REAL)).doesNotThrowAnyException();
        assertThatCode(() -> new DevSecretsGuard(env(), REAL, REAL)).doesNotThrowAnyException();
        assertThatCode(() -> new DevSecretsGuard(env("dev"), DEV_JWT, DEV_TOKEN)).doesNotThrowAnyException();
    }

    @Test
    void theGuardKnowsExactlyThePlaceholdersApplicationDevPropertiesPublishes() throws IOException {
        Properties dev = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/application-dev.properties")) {
            dev.load(in);
        }

        assertThat(dev.getProperty("franchise.auth.jwt-secret")).endsWith(":" + DEV_JWT + "}");
        assertThat(dev.getProperty("rider.internal.service-token")).endsWith(":" + DEV_TOKEN + "}");
        assertThat(SecurityConstants.KNOWN_DEV_SECRETS).containsExactlyInAnyOrder(DEV_JWT, DEV_TOKEN);
    }

    @Test
    void theBaseConfigurationActivatesNoProfileAndHasNoSecretDefaults() throws IOException {
        Properties base = new Properties();
        try (InputStream in = getClass().getResourceAsStream("/application.properties")) {
            base.load(in);
        }

        assertThat(base).doesNotContainKey("spring.profiles.active");
        assertThat(base.getProperty("franchise.auth.jwt-secret")).isEqualTo("${jwt-secret:${JWT_SECRET}}");
        assertThat(base.getProperty("rider.internal.service-token")).isEqualTo("${RIDER_INTERNAL_SERVICE_TOKEN}");
    }
}
