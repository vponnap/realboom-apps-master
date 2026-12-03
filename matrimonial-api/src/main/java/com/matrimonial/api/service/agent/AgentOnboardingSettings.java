package com.matrimonial.api.service.agent;

import com.matrimonial.api.config.AgentOnboardingProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.railcab.configclient.ConfigClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The agent onboarding policy the service reads at run time. Each getter returns the live value from Rider_ConfigService
 * when live config is enabled ({@code rider.config.live.enabled=true}), and the value of
 * {@link AgentOnboardingProperties} otherwise, which is also the fallback when Config is unreachable. Changing a setting
 * in Admin > Settings therefore takes effect within the poll interval, with no redeploy.
 */
@Component
public class AgentOnboardingSettings {

    private final AgentOnboardingProperties properties;
    private final ConfigClient config;

    @Autowired
    public AgentOnboardingSettings(AgentOnboardingProperties properties, ObjectProvider<ConfigClient> config) {
        this(properties, config.getIfAvailable());
    }

    /** Settings backed by the properties alone, with no live config. */
    public AgentOnboardingSettings(AgentOnboardingProperties properties) {
        this(properties, (ConfigClient) null);
    }

    private AgentOnboardingSettings(AgentOnboardingProperties properties, ConfigClient config) {
        this.properties = properties;
        this.config = config;
    }

    /** Whether Ops still confirm the money before a customer an agent added is activated. */
    public boolean approvalRequired() {
        return config == null ? properties.isApprovalRequired()
                : config.getBoolean(AgentOnboardingSettingKeys.APPROVAL_REQUIRED, properties.isApprovalRequired());
    }

    /** Whether the agent must confirm that they collected the amount. */
    public boolean consentRequired() {
        return config == null ? properties.isConsentRequired()
                : config.getBoolean(AgentOnboardingSettingKeys.CONSENT_REQUIRED, properties.isConsentRequired());
    }

    /** Whether a plan must be chosen when a fee is collected. */
    public boolean planRequired() {
        return config == null ? properties.isPlanRequired()
                : config.getBoolean(AgentOnboardingSettingKeys.PLAN_REQUIRED, properties.isPlanRequired());
    }

    /** Whether a profile an agent adds still waits for a moderator before it is visible. */
    public boolean profileReviewRequired() {
        return config == null ? properties.isProfileReviewRequired()
                : config.getBoolean(AgentOnboardingSettingKeys.PROFILE_REVIEW_REQUIRED, properties.isProfileReviewRequired());
    }

    /** The offline modes an agent may record; unknown names are ignored, and when none is valid the property default applies. */
    public Set<DomainEnums.OfflinePaymentMode> offlinePaymentModes() {
        if (config == null) {
            return properties.getOfflinePaymentModes();
        }
        String fallback = properties.getOfflinePaymentModes().stream().map(Enum::name).collect(Collectors.joining(","));
        Set<DomainEnums.OfflinePaymentMode> parsed = parseModes(config.getString(AgentOnboardingSettingKeys.OFFLINE_PAYMENT_MODES, fallback));
        return parsed.isEmpty() ? properties.getOfflinePaymentModes() : parsed;
    }

    static Set<DomainEnums.OfflinePaymentMode> parseModes(String raw) {
        Set<DomainEnums.OfflinePaymentMode> modes = EnumSet.noneOf(DomainEnums.OfflinePaymentMode.class);
        if (raw == null) {
            return modes;
        }
        Stream.of(raw.split("[,\\s]+")).map(part -> part.trim().toUpperCase(Locale.ROOT)).filter(part -> !part.isEmpty())
                .forEach(part -> {
                    try {
                        modes.add(DomainEnums.OfflinePaymentMode.valueOf(part));
                    } catch (IllegalArgumentException ignored) {
                        // an unknown mode in Settings is skipped rather than failing the screen
                    }
                });
        return modes;
    }
}
