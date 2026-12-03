package com.railcab.franchise.adapter.out.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.railcab.configclient.ConfigClient;
import com.railcab.franchise.config.DemandAlertProperties;
import com.railcab.franchise.domain.demand.DemandAlertRecipients;
import com.railcab.franchise.domain.demand.DemandAlertRule;
import com.railcab.franchise.domain.demand.DemandAlertSettings;
import com.railcab.franchise.domain.demand.DemandConstants;

/**
 * The organization's demand alert rule from Rider_ConfigService when the live Config client is on, read for that organization
 * (it is sent as {@code X-Tenant-Id} and is part of the client's cache key). Without the client, when Config cannot answer, or
 * for a value out of range, the service's own properties apply.
 */
@Component
class ConfigDemandAlertSettings implements DemandAlertSettings {

    private final DemandAlertProperties defaults;
    private final ConfigClient config;

    /** Spring constructor: the Config client exists only when the live client is switched on. */
    @Autowired
    ConfigDemandAlertSettings(DemandAlertProperties defaults, ObjectProvider<ConfigClient> config) {
        this(defaults, config.getIfAvailable());
    }

    ConfigDemandAlertSettings(DemandAlertProperties defaults, ConfigClient config) {
        this.defaults = defaults;
        this.config = config;
    }

    @Override
    public DemandAlertRule rule(String tenantId) {
        if (config == null) {
            return new DemandAlertRule(defaults.threshold(), defaults.windowDays(), defaults.repeatDays(),
                    DemandAlertRecipients.parse(defaults.recipients()));
        }
        int threshold = config.getInt(DemandAlertSettingKeys.THRESHOLD, null, tenantId, defaults.threshold());
        int window = config.getInt(DemandAlertSettingKeys.WINDOW_DAYS, null, tenantId, defaults.windowDays());
        int repeat = config.getInt(DemandAlertSettingKeys.REPEAT_DAYS, null, tenantId, defaults.repeatDays());
        String recipients = config.getString(DemandAlertSettingKeys.RECIPIENTS, null, tenantId, defaults.recipients());
        return new DemandAlertRule(threshold < 0 ? defaults.threshold() : threshold, days(window, defaults.windowDays()),
                days(repeat, defaults.repeatDays()), DemandAlertRecipients.parse(recipients));
    }

    private static int days(int value, int fallback) {
        return value >= 1 && value <= DemandConstants.ALERT_MAX_DAYS ? value : fallback;
    }
}
