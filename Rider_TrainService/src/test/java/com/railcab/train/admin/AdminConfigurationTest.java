package com.railcab.train.admin;

import com.railcab.train.admin.uam.UamDirectoryProperties;
import com.railcab.train.admin.uam.UamUserDirectory;
import com.railcab.train.config.TrainSecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Wiring of the user directory: UAM-backed by default, quiet and empty when no UAM URL is configured. */
class AdminConfigurationTest {

    private static final TrainSecurityProperties SECURITY =
            new TrainSecurityProperties("test-secret-test-secret-test-secret-123456", "cb");
    private final AdminConfiguration config = new AdminConfiguration();

    @Test
    void buildsTheUamBackedDirectoryWithAUrl() {
        UserDirectory dir = config.uamUserDirectory(WebClient.builder(),
                new UamDirectoryProperties(null, "http://uam.invalid:1", null, null, null, null, null, null), SECURITY);
        assertThat(dir).isInstanceOf(UamUserDirectory.class);
    }

    @Test
    void withoutAUrlItAnswersNobodyInsteadOfCallingAGuessedAddress() {
        UserDirectory dir = config.uamUserDirectory(WebClient.builder(),
                new UamDirectoryProperties(null, "  ", null, null, null, null, null, null), SECURITY);
        assertThat(dir.findAll(List.of("u1"))).isEmpty();
        assertThat(dir.find("u1")).isEmpty();
    }

    @Test
    void theNoopFallbackKnowsNobody() {
        assertThat(config.noopUserDirectory().findAll(List.of("u1"))).isEmpty();
    }

    @Test
    void propertiesDefaultAndClamp() {
        UamDirectoryProperties p = new UamDirectoryProperties(null, null, null, null, null, 0, 500, -1);
        assertThat(p.enabled()).isTrue();
        assertThat(p.url()).isEmpty();
        assertThat(p.batchSize()).isEqualTo(100);
        assertThat(p.cacheMaxEntries()).isEqualTo(5000);
        assertThat(p.maxLookupsPerCall()).isEqualTo(1000);
    }
}
