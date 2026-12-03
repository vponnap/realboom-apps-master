package com.rider.rideservice.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigClientConfigTest {

    /** Nothing listens on port 1: the city lookup must answer UNKNOWN (never refuse, never throw). */
    private final ConfigClientConfig config = new ConfigClientConfig("http://127.0.0.1:1", "token", 30);

    @Test
    void cityLocator_unreachableConfig_answersUnknown() {
        CityLocator locator = config.cityLocator();

        assertThat(locator.locate(17.4, 78.5, "org-a").status()).isEqualTo(CityLookup.Status.UNKNOWN);
        assertThat(locator.byCode("HYD", "org-a")).isEmpty();
    }

    @Test
    void configClient_unreachableConfig_returnsTheFallback() {
        try (ConfigClient client = config.configClient()) {
            assertThat(client.getBoolean(RideSettingKeys.SERVICEABILITY_ENFORCE, "HYD", "org-a", false)).isFalse();
        }
    }
}
