package com.rider.workflowservice.notification;

import com.railcab.configclient.ConfigClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The workflow settings read at run time. Each getter returns the live value from Rider_ConfigService when
 * live config is enabled ({@code rider.config.live.enabled=true}), and the value of the property otherwise, which
 * is also the fallback when Config is unreachable. Behaviour is unchanged until live config is switched on.
 */
@Component
public class WorkflowSettings {

    private final String defaultChannelsProperty;
    private final ConfigClient configClient;

    /** Spring constructor: the property value is the fallback; a live client is used only when one exists. */
    @Autowired
    public WorkflowSettings(@Value("${workflow.notifications.default-channels:IN_APP,FCM_PUSH}") String defaultChannelsProperty,
                            ObjectProvider<ConfigClient> configClient) {
        this(defaultChannelsProperty, configClient.getIfAvailable());
    }

    /** Settings backed by the property alone, with no live config. */
    public WorkflowSettings(String defaultChannelsProperty) {
        this(defaultChannelsProperty, (ConfigClient) null);
    }

    private WorkflowSettings(String defaultChannelsProperty, ConfigClient configClient) {
        this.defaultChannelsProperty = defaultChannelsProperty;
        this.configClient = configClient;
    }

    /**
     * Channels for a step that names none: the live comma-separated list (trimmed, blanks dropped, unknown names
     * ignored), or the property's list when there is no live client or the live value gives no channel.
     */
    public List<String> notificationDefaultChannels() {
        List<String> fallback = StepNotificationSettings.parseChannels(defaultChannelsProperty);
        if (configClient == null) {
            return fallback;
        }
        List<String> live = StepNotificationSettings.parseChannels(
                configClient.getString(WorkflowSettingKeys.NOTIFICATION_DEFAULT_CHANNELS, defaultChannelsProperty));
        return live.isEmpty() ? fallback : live;
    }
}
