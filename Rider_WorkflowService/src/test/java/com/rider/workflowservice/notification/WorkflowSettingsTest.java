package com.rider.workflowservice.notification;

import com.railcab.configclient.ConfigClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowSettingsTest {

    private static final String PROPERTY = "IN_APP,FCM_PUSH";

    @SuppressWarnings("unchecked")
    private WorkflowSettings withClient(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new WorkflowSettings(PROPERTY, provider);
    }

    @Test
    void withoutLiveConfig_usesTheProperty() {
        assertThat(new WorkflowSettings(PROPERTY).notificationDefaultChannels()).containsExactly("IN_APP", "FCM_PUSH");
    }

    @Test
    void withLiveConfig_usesTheConfigValueAndPassesThePropertyAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(WorkflowSettingKeys.NOTIFICATION_DEFAULT_CHANNELS), eq(PROPERTY)))
                .thenReturn(" sms , , email ");

        List<String> channels = withClient(client).notificationDefaultChannels();

        assertThat(channels).containsExactlyInAnyOrder("SMS", "EMAIL");
    }

    @Test
    void liveValueWithNoChannel_fallsBackToTheProperty() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(WorkflowSettingKeys.NOTIFICATION_DEFAULT_CHANNELS), eq(PROPERTY))).thenReturn(" , ");

        assertThat(withClient(client).notificationDefaultChannels()).containsExactly("IN_APP", "FCM_PUSH");
    }
}
