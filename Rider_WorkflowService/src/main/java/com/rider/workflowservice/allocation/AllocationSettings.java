package com.rider.workflowservice.allocation;

import com.railcab.configclient.ConfigClient;
import com.rider.workflowservice.notification.WorkflowSettingKeys;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The allocation policy read at run time. Each value is the live setting from Rider_ConfigService when live config is
 * enabled ({@code rider.config.live.enabled=true}) and the property otherwise, which is also the fallback when Config is
 * unreachable. With nothing configured every process stays on {@link AllocationStrategy#POOL}, so behaviour is unchanged
 * until an administrator turns allocation on for a process.
 */
@Component
public class AllocationSettings {

    private final String defaultStrategyProperty;
    private final String rulesProperty;
    private final ConfigClient configClient;

    @Autowired
    public AllocationSettings(@Value("${workflow.allocation.default-strategy:POOL}") String defaultStrategyProperty,
                              @Value("${workflow.allocation.rules:}") String rulesProperty,
                              ObjectProvider<ConfigClient> configClient) {
        this(defaultStrategyProperty, rulesProperty, configClient.getIfAvailable());
    }

    /** Settings backed by the properties alone, with no live config. */
    public AllocationSettings(String defaultStrategyProperty, String rulesProperty) {
        this(defaultStrategyProperty, rulesProperty, (ConfigClient) null);
    }

    private AllocationSettings(String defaultStrategyProperty, String rulesProperty, ConfigClient configClient) {
        this.defaultStrategyProperty = defaultStrategyProperty;
        this.rulesProperty = rulesProperty;
        this.configClient = configClient;
    }

    /** The strategy for a process, from the current default and per-process settings. */
    public AllocationStrategy strategyFor(String processKey) {
        String defaultStrategy = defaultStrategyProperty;
        String rules = rulesProperty;
        if (configClient != null) {
            defaultStrategy = configClient.getString(WorkflowSettingKeys.ALLOCATION_DEFAULT_STRATEGY, defaultStrategyProperty);
            rules = configClient.getString(WorkflowSettingKeys.ALLOCATION_RULES, rulesProperty);
        }
        return AllocationRules.parse(defaultStrategy, rules).strategyFor(processKey);
    }
}
