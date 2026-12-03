package com.railcab.franchise.adapter.out.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.configclient.ConfigClient;
import com.railcab.franchise.config.DemandAlertProperties;
import com.railcab.franchise.domain.demand.DemandAlertRule;

/** The rule per organization: Config's values for that organization, the properties without Config, defaults for nonsense. */
class ConfigDemandAlertSettingsTest {
    private final DemandAlertProperties defaults = new DemandAlertProperties(true, 25, 30, 30, "ops@x.co", 500, 50);

    @Test
    void withoutConfigThePropertiesApply() {
        DemandAlertRule rule = new ConfigDemandAlertSettings(defaults, (ConfigClient) null).rule("org-a");

        assertThat(rule).isEqualTo(new DemandAlertRule(25, 30, 30, List.of("ops@x.co")));
    }

    @Test
    void theOrganizationsOwnValuesAreReadForThatOrganization() {
        ConfigClient config = mock(ConfigClient.class);
        when(config.getInt(eq(DemandAlertSettingKeys.THRESHOLD), isNull(), eq("org-a"), anyInt())).thenReturn(10);
        when(config.getInt(eq(DemandAlertSettingKeys.WINDOW_DAYS), isNull(), eq("org-a"), anyInt())).thenReturn(7);
        when(config.getInt(eq(DemandAlertSettingKeys.REPEAT_DAYS), isNull(), eq("org-a"), anyInt())).thenReturn(90);
        when(config.getString(eq(DemandAlertSettingKeys.RECIPIENTS), isNull(), eq("org-a"), anyString())).thenReturn("a@a.co, B@a.co");

        DemandAlertRule rule = new ConfigDemandAlertSettings(defaults, config).rule("org-a");

        assertThat(rule).isEqualTo(new DemandAlertRule(10, 7, 90, List.of("a@a.co", "b@a.co")));
    }

    @Test
    void valuesOutOfRangeFallBackToTheDefaults() {
        ConfigClient config = mock(ConfigClient.class);
        when(config.getInt(eq(DemandAlertSettingKeys.THRESHOLD), isNull(), eq("org-a"), anyInt())).thenReturn(-1);
        when(config.getInt(eq(DemandAlertSettingKeys.WINDOW_DAYS), isNull(), eq("org-a"), anyInt())).thenReturn(0);
        when(config.getInt(eq(DemandAlertSettingKeys.REPEAT_DAYS), isNull(), eq("org-a"), anyInt())).thenReturn(400);
        when(config.getString(eq(DemandAlertSettingKeys.RECIPIENTS), isNull(), eq("org-a"), anyString())).thenReturn("");

        DemandAlertRule rule = new ConfigDemandAlertSettings(defaults, config).rule("org-a");

        assertThat(rule).isEqualTo(new DemandAlertRule(25, 30, 30, List.of()));
        assertThat(new DemandAlertRule(0, 30, 30, null).enabled()).isFalse();
    }
}
