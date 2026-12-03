package com.matrimonial.api.service.agent;

import com.matrimonial.api.config.AgentOnboardingProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.railcab.configclient.ConfigClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The agent onboarding policy: Config service value when live config is on, the properties otherwise. */
class AgentOnboardingSettingsTest {

    private final AgentOnboardingProperties properties = new AgentOnboardingProperties();

    @SuppressWarnings("unchecked")
    private AgentOnboardingSettings live(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new AgentOnboardingSettings(properties, provider);
    }

    @Test
    void withoutLiveConfigTheDeploymentPropertiesApply() {
        AgentOnboardingSettings settings = new AgentOnboardingSettings(properties);

        assertThat(settings.approvalRequired()).isFalse();
        assertThat(settings.consentRequired()).isTrue();
        assertThat(settings.planRequired()).isFalse();
        assertThat(settings.offlinePaymentModes()).containsExactly(DomainEnums.OfflinePaymentMode.CASH);
    }

    @Test
    void aValueChangedInAdminSettingsWinsOverTheProperties() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getBoolean(eq(AgentOnboardingSettingKeys.APPROVAL_REQUIRED), anyBoolean())).thenReturn(true);
        when(client.getBoolean(eq(AgentOnboardingSettingKeys.CONSENT_REQUIRED), anyBoolean())).thenReturn(false);
        when(client.getBoolean(eq(AgentOnboardingSettingKeys.PLAN_REQUIRED), anyBoolean())).thenReturn(true);
        when(client.getString(eq(AgentOnboardingSettingKeys.OFFLINE_PAYMENT_MODES), anyString())).thenReturn("cash, upi");
        AgentOnboardingSettings settings = live(client);

        assertThat(settings.approvalRequired()).isTrue();
        assertThat(settings.consentRequired()).isFalse();
        assertThat(settings.planRequired()).isTrue();
        assertThat(settings.offlinePaymentModes())
                .isEqualTo(EnumSet.of(DomainEnums.OfflinePaymentMode.CASH, DomainEnums.OfflinePaymentMode.UPI));
    }

    @Test
    void unknownModesAreIgnoredAndAnEmptyListFallsBackToTheProperties() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(AgentOnboardingSettingKeys.OFFLINE_PAYMENT_MODES), anyString())).thenReturn("BITCOIN, UPI");
        assertThat(live(client).offlinePaymentModes()).containsExactly(DomainEnums.OfflinePaymentMode.UPI);

        when(client.getString(eq(AgentOnboardingSettingKeys.OFFLINE_PAYMENT_MODES), anyString())).thenReturn("BITCOIN");
        assertThat(live(client).offlinePaymentModes()).containsExactly(DomainEnums.OfflinePaymentMode.CASH);
    }
}
