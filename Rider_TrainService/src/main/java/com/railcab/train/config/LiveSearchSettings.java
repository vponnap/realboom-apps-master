package com.railcab.train.config;

import com.railcab.configclient.ConfigClient;
import com.railcab.train.search.SearchSettings;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Adapter for {@link SearchSettings}. Returns the live value from Rider_ConfigService when live config is
 * enabled ({@code rider.config.live.enabled=true}), and the {@code railcab.train.rate-limit.search-per-minute}
 * property otherwise, which is also the fallback when Config is unreachable. Behaviour is unchanged until
 * live config is switched on.
 */
@Component
public class LiveSearchSettings implements SearchSettings {

    private final int searchPerMinuteProperty;
    private final ConfigClient configClient;

    @Autowired
    public LiveSearchSettings(@Value("${railcab.train.rate-limit.search-per-minute:60}") int searchPerMinuteProperty,
                              ObjectProvider<ConfigClient> configClient) {
        this(searchPerMinuteProperty, configClient.getIfAvailable());
    }

    /** Settings backed by the property alone, with no live config. */
    public LiveSearchSettings(int searchPerMinuteProperty) {
        this(searchPerMinuteProperty, (ConfigClient) null);
    }

    private LiveSearchSettings(int searchPerMinuteProperty, ConfigClient configClient) {
        this.searchPerMinuteProperty = searchPerMinuteProperty;
        this.configClient = configClient;
    }

    @Override
    public int searchRateLimitPerMinute() {
        return configClient == null ? searchPerMinuteProperty
                : configClient.getInt(TrainSettingKeys.SEARCH_RATE_LIMIT_PER_MINUTE, searchPerMinuteProperty);
    }
}
