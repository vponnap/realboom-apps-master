package com.rider.onboardingservice.service;

import com.railcab.configclient.ConfigClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The onboarding settings read at run time. Each getter returns the live value from Rider_ConfigService when
 * live config is enabled ({@code rider.config.live.enabled=true}), and the value of the property otherwise, which
 * is also the fallback when Config is unreachable. Behaviour is unchanged until live config is switched on.
 */
@Component
public class OnboardingSettings {

    private final String channelsProperty;
    private final ConfigClient configClient;

    /** Spring constructor: the property value is the fallback; a live client is used only when one exists. */
    @Autowired
    public OnboardingSettings(@Value("${onboarding.notifications.channels:EMAIL,SMS}") String channelsProperty,
                              ObjectProvider<ConfigClient> configClient) {
        this(channelsProperty, configClient.getIfAvailable());
    }

    /** Settings backed by the property alone, with no live config. */
    public OnboardingSettings(String channelsProperty) {
        this(channelsProperty, (ConfigClient) null);
    }

    private OnboardingSettings(String channelsProperty, ConfigClient configClient) {
        this.channelsProperty = channelsProperty;
        this.configClient = configClient;
    }

    /**
     * Channels the applicant is notified on: the live comma-separated list (trimmed, blanks dropped, unknown names
     * ignored), or the property's list when there is no live client or the live value gives no channel.
     */
    public List<String> notificationChannels() {
        List<String> fallback = ApplicantNotifier.parseChannels(channelsProperty);
        if (configClient == null) {
            return fallback;
        }
        List<String> live = ApplicantNotifier.parseChannels(
                configClient.getString(OnboardingSettingKeys.NOTIFICATION_CHANNELS, channelsProperty));
        return live.isEmpty() ? fallback : live;
    }
}
