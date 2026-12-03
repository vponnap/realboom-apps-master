package com.rider.onboardingservice.service;

import com.railcab.configclient.ConfigClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OnboardingSettingsTest {

    private static final String PROPERTY = "EMAIL,SMS";

    @SuppressWarnings("unchecked")
    private OnboardingSettings withClient(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new OnboardingSettings(PROPERTY, provider);
    }

    @Test
    void withoutLiveConfig_usesTheProperty() {
        assertThat(new OnboardingSettings(PROPERTY).notificationChannels()).containsExactly("EMAIL", "SMS");
    }

    @Test
    void withLiveConfig_usesTheConfigValueAndPassesThePropertyAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(OnboardingSettingKeys.NOTIFICATION_CHANNELS), eq(PROPERTY)))
                .thenReturn(" whatsapp , , sms ");

        assertThat(withClient(client).notificationChannels()).containsExactly("SMS", "WHATSAPP");
    }

    @Test
    void liveValueWithNoChannel_fallsBackToTheProperty() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(OnboardingSettingKeys.NOTIFICATION_CHANNELS), eq(PROPERTY))).thenReturn(" , ");

        assertThat(withClient(client).notificationChannels()).containsExactly("EMAIL", "SMS");
    }
}
