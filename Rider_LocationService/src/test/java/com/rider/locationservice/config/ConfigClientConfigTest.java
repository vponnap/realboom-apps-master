package com.rider.locationservice.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.city.CityLookup;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigClientConfigTest {

    /** Nothing listens on port 1: both clients must degrade, never throw. */
    private final ConfigClientConfig config = new ConfigClientConfig("http://127.0.0.1:1", "token", 30);

    @Test
    void cityLocator_unreachableConfig_answersUnknown() {
        assertThat(config.cityLocator().locate(17.4, 78.5, "org-a").status()).isEqualTo(CityLookup.Status.UNKNOWN);
    }

    @Test
    void configClient_unreachableConfig_returnsTheFallback() {
        try (ConfigClient client = config.configClient()) {
            assertThat(client.getDecimal(LocationSettingKeys.NEARBY_DISPLAY_RADIUS_KM, "HYD", "org-a",
                    new BigDecimal("3"))).isEqualByComparingTo("3");
        }
    }
}
