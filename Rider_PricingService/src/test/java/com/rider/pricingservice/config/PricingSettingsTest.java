package com.rider.pricingservice.config;

import com.railcab.configclient.ConfigClient;
import com.rider.pricingservice.security.FareQuoteProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PricingSettingsTest {

    private final FareQuoteProperties properties = new FareQuoteProperties();

    @SuppressWarnings("unchecked")
    private PricingSettings withClient(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new PricingSettings(properties, provider);
    }

    @Test
    void withoutLiveConfig_usesTheProperty() {
        assertThat(new PricingSettings(properties).fareQuoteTtlMinutes()).isEqualTo(10);
    }

    @Test
    void withLiveConfig_usesTheConfigValueAndPassesThePropertyAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getLong(eq(PricingSettingKeys.FARE_QUOTE_TTL_MINUTES), eq(10L))).thenReturn(25L);

        assertThat(withClient(client).fareQuoteTtlMinutes()).isEqualTo(25);
    }

    @Test
    void noClientAvailable_fallsBackToTheProperty() {
        assertThat(withClient(null).fareQuoteTtlMinutes()).isEqualTo(10);
    }
}
