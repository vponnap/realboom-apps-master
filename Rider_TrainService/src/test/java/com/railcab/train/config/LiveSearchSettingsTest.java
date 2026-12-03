package com.railcab.train.config;

import com.railcab.configclient.ConfigClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LiveSearchSettingsTest {

    @Test
    void withoutLiveConfig_usesTheProperty() {
        assertThat(new LiveSearchSettings(60).searchRateLimitPerMinute()).isEqualTo(60);
    }

    @Test
    @SuppressWarnings("unchecked")
    void withLiveConfig_usesTheConfigValueAndPassesThePropertyAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getInt(eq(TrainSettingKeys.SEARCH_RATE_LIMIT_PER_MINUTE), eq(60))).thenReturn(120);
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);

        assertThat(new LiveSearchSettings(60, provider).searchRateLimitPerMinute()).isEqualTo(120);
    }
}
