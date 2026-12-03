package com.rider.rideservice.config;

import com.railcab.configclient.ConfigClient;
import com.rider.rideservice.serviceability.DropOutsideAreaPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RideSettingsTest {

    private final RideServiceProperties properties = new RideServiceProperties(null, null, null, null, null);

    @SuppressWarnings("unchecked")
    private RideSettings withClient(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new RideSettings(properties, provider);
    }

    @Test
    void withoutLiveConfig_usesTheProperties() {
        RideSettings settings = new RideSettings(properties);

        assertThat(settings.cancellation().driverArrivingFee()).isEqualByComparingTo("50.00");
        assertThat(settings.startOtp().maxAttempts()).isEqualTo(5);
        assertThat(settings.startOtp().lockoutMinutes()).isEqualTo(10);
        assertThat(settings.dispatch().noDriverTimeoutSeconds()).isEqualTo(240);
        assertThat(settings.scheduledRide().maxAdvanceDays()).isEqualTo(30);
        assertThat(settings.sos().escalationThresholdMinutes()).isEqualTo(10);
    }

    @Test
    void withLiveConfig_feeStaysExactAndFallbackIsThePropertyValue() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getDecimal(eq(RideSettingKeys.DRIVER_ARRIVING_FEE), isNull(), isNull(), eq(new BigDecimal("50.00"))))
                .thenReturn(new BigDecimal("75.50"));

        assertThat(withClient(client).cancellation().driverArrivingFee()).isEqualByComparingTo("75.50");
    }

    @Test
    void withLiveConfig_startOtpLimitsComeFromConfig() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getInt(eq(RideSettingKeys.START_OTP_MAX_ATTEMPTS), isNull(), isNull(), eq(5))).thenReturn(3);
        when(client.getInt(eq(RideSettingKeys.START_OTP_LOCKOUT_MINUTES), isNull(), isNull(), eq(10))).thenReturn(30);

        RideServiceProperties.StartOtp limits = withClient(client).startOtp();

        assertThat(limits.maxAttempts()).isEqualTo(3);
        assertThat(limits.lockoutMinutes()).isEqualTo(30);
    }

    @Test
    void withLiveConfig_sosEscalationIdsAreSplitAndTrimmed() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(RideSettingKeys.SOS_ESCALATION_NOTIFY_USER_IDS), isNull(), isNull(), eq(""))).thenReturn(" u1, u2 ,,u3 ");
        when(client.getInt(eq(RideSettingKeys.SOS_ESCALATION_THRESHOLD_MINUTES), isNull(), isNull(), eq(10))).thenReturn(5);
        when(client.getBoolean(eq(RideSettingKeys.SOS_NOTIFY_CONTACTS_ON_CREATE), isNull(), isNull(), eq(true))).thenReturn(false);

        RideServiceProperties.Sos sos = withClient(client).sos();

        assertThat(sos.escalationNotifyUserIds()).isEqualTo(List.of("u1", "u2", "u3"));
        assertThat(sos.escalationThresholdMinutes()).isEqualTo(5);
        assertThat(sos.notifyContactsOnCreate()).isFalse();
    }

    @Test
    void withLiveConfig_invalidValuesFallBackThroughTheRecordDefaults() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getInt(eq(RideSettingKeys.START_OTP_MAX_ATTEMPTS), isNull(), isNull(), eq(5))).thenReturn(0);

        // The record's own guard (<= 0 means "use the default") still applies to live values.
        assertThat(withClient(client).startOtp().maxAttempts()).isEqualTo(5);
    }

    @Test
    void cityAndOrganizationAreSentWithEveryRead() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getDecimal(eq(RideSettingKeys.DRIVER_ARRIVING_FEE), eq("HYD"), eq("org-a"), eq(new BigDecimal("50.00"))))
                .thenReturn(new BigDecimal("30.00"));
        when(client.getInt(eq(RideSettingKeys.START_OTP_MAX_ATTEMPTS), eq("HYD"), eq("org-a"), eq(5))).thenReturn(4);
        when(client.getInt(eq(RideSettingKeys.START_OTP_LOCKOUT_MINUTES), eq("HYD"), eq("org-a"), eq(10))).thenReturn(10);
        when(client.getInt(eq(RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS), eq("HYD"), eq("org-a"), eq(240))).thenReturn(200);
        when(client.getInt(eq(RideSettingKeys.SCHEDULED_MAX_ADVANCE_DAYS), eq("HYD"), eq("org-a"), eq(30))).thenReturn(7);
        when(client.getInt(eq(RideSettingKeys.SCHEDULED_REMINDER_LEAD_MINUTES), eq("HYD"), eq("org-a"), eq(30))).thenReturn(30);
        when(client.getString(eq(RideSettingKeys.SOS_ESCALATION_NOTIFY_USER_IDS), eq("HYD"), eq("org-a"), eq(""))).thenReturn("ops");
        when(client.getInt(eq(RideSettingKeys.SOS_ESCALATION_THRESHOLD_MINUTES), eq("HYD"), eq("org-a"), eq(10))).thenReturn(3);
        when(client.getBoolean(eq(RideSettingKeys.SOS_NOTIFY_CONTACTS_ON_CREATE), eq("HYD"), eq("org-a"), eq(true))).thenReturn(true);

        RideSettings settings = withClient(client);

        assertThat(settings.cancellation("HYD", "org-a").driverArrivingFee()).isEqualByComparingTo("30.00");
        assertThat(settings.startOtp("HYD", "org-a").maxAttempts()).isEqualTo(4);
        assertThat(settings.dispatch("HYD", "org-a").noDriverTimeoutSeconds()).isEqualTo(200);
        assertThat(settings.scheduledRide("HYD", "org-a").maxAdvanceDays()).isEqualTo(7);
        assertThat(settings.sos("HYD", "org-a").escalationNotifyUserIds()).containsExactly("ops");
        assertThat(settings.sos("HYD", "org-a").escalationThresholdMinutes()).isEqualTo(3);
        // another organization's read is a separate lookup: org A's value is never returned for it
        assertThat(settings.cancellation("HYD", "org-b").driverArrivingFee()).isEqualByComparingTo("50.00");
    }

    @Test
    void noDriverTimeout_isClampedToTheAllowedRange() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getInt(eq(RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS), eq("HYD"), isNull(), eq(240))).thenReturn(900);
        when(client.getInt(eq(RideSettingKeys.SEARCH_NO_DRIVER_TIMEOUT_SECONDS), eq("BLR"), isNull(), eq(240))).thenReturn(30);
        RideSettings settings = withClient(client);

        assertThat(settings.dispatch("HYD", null).noDriverTimeoutSeconds()).isEqualTo(300);
        assertThat(settings.dispatch("BLR", null).noDriverTimeoutSeconds()).isEqualTo(180);
        assertThat(new RideSettings(new RideServiceProperties(new RideServiceProperties.Dispatch(1000), null, null, null,
                null)).dispatch().noDriverTimeoutSeconds()).isEqualTo(300);
    }

    @Test
    void serviceabilitySettings_offAndAllowWithoutLiveConfig() {
        RideSettings settings = new RideSettings(properties);

        assertThat(settings.serviceabilityEnforced("HYD", "org-a")).isFalse();
        assertThat(settings.dropOutsideArea("HYD", "org-a")).isEqualTo(DropOutsideAreaPolicy.ALLOW);
        assertThat(settings.cancellation("HYD", "org-a").driverArrivingFee()).isEqualByComparingTo("50.00");
        assertThat(settings.startOtp("HYD", "org-a").maxAttempts()).isEqualTo(5);
        assertThat(settings.dispatch("HYD", "org-a").noDriverTimeoutSeconds()).isEqualTo(240);
        assertThat(settings.scheduledRide("HYD", "org-a").maxAdvanceDays()).isEqualTo(30);
        assertThat(settings.sos("HYD", "org-a").escalationThresholdMinutes()).isEqualTo(10);
    }

    @Test
    void tripEarlyDropAndShareSettings_areTheCatalogueDefaultsWithoutLiveConfig() {
        RideSettings settings = new RideSettings(properties);

        assertThat(settings.tripLocation("HYD", "org-a")).isEqualTo(new TripLocationSettings(500, 500, true, 60, true));
        assertThat(settings.earlyDrop("HYD", "org-a"))
                .isEqualTo(new EarlyDropSettings(180, com.rider.rideservice.model.EarlyDropTimeoutAction.ESCALATE, 45));
        assertThat(settings.earlyDrop("HYD", "org-a").voiceCallEnabled()).isTrue();
        assertThat(settings.driverNearbyRadiusMeters("HYD", "org-a")).isEqualTo(1000);
        assertThat(settings.waitingFreeMinutes("HYD", "org-a")).isEqualTo(3);
        assertThat(settings.shareLinks("HYD", "org-a")).isEqualTo(new ShareLinkSettings("", 6, 10));
        assertThat(settings.shareLinks("HYD", "org-a").enabled()).isFalse();
    }

    @Test
    void tripEarlyDropAndShareSettings_readPerCityAndOrganization() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getInt(RideSettingKeys.ARRIVAL_RADIUS_METERS, "HYD", "org-a", 500)).thenReturn(200);
        when(client.getInt(RideSettingKeys.COMPLETION_RADIUS_METERS, "HYD", "org-a", 500)).thenReturn(300);
        when(client.getBoolean(RideSettingKeys.LOCATION_CHECK_ENFORCE, "HYD", "org-a", true)).thenReturn(true);
        when(client.getInt(RideSettingKeys.LOCATION_MAX_AGE_SECONDS, "HYD", "org-a", 60)).thenReturn(30);
        when(client.getBoolean(RideSettingKeys.LOCATION_OVERRIDE_ALLOWED, "HYD", "org-a", true)).thenReturn(false);
        when(client.getInt(RideSettingKeys.EARLY_DROP_CONFIRM_TIMEOUT_SECONDS, "HYD", "org-a", 180)).thenReturn(45);
        when(client.getString(RideSettingKeys.EARLY_DROP_TIMEOUT_ACTION, "HYD", "org-a", "ESCALATE")).thenReturn("reject");
        when(client.getString(RideSettingKeys.EARLY_DROP_TIMEOUT_ACTION, "VJA", "org-a", "ESCALATE")).thenReturn("maybe");
        when(client.getInt(RideSettingKeys.EARLY_DROP_VOICE_CALL_AFTER_SECONDS, "HYD", "org-a", 45)).thenReturn(0);
        when(client.getInt(RideSettingKeys.DRIVER_NEARBY_RADIUS_METERS, "HYD", "org-a", 1000)).thenReturn(400);
        when(client.getInt(RideSettingKeys.WAITING_FREE_MINUTES, "HYD", "org-a", 3)).thenReturn(5);
        when(client.getInt(RideSettingKeys.WAITING_FREE_MINUTES, "VJA", "org-a", 3)).thenReturn(-2);
        when(client.getString(RideSettingKeys.SHARE_BASE_URL, "HYD", "org-a", "")).thenReturn("https://ride.example.com");
        when(client.getInt(RideSettingKeys.SHARE_MAX_HOURS, "HYD", "org-a", 6)).thenReturn(3);
        when(client.getInt(RideSettingKeys.SHARE_ENDED_GRACE_MINUTES, "HYD", "org-a", 10)).thenReturn(5);

        RideSettings settings = withClient(client);

        assertThat(settings.tripLocation("HYD", "org-a")).isEqualTo(new TripLocationSettings(200, 300, true, 30, false));
        assertThat(settings.earlyDrop("HYD", "org-a"))
                .isEqualTo(new EarlyDropSettings(45, com.rider.rideservice.model.EarlyDropTimeoutAction.REJECT, 0));
        assertThat(settings.earlyDrop("HYD", "org-a").voiceCallEnabled()).isFalse();
        assertThat(settings.earlyDrop("VJA", "org-a").timeoutAction())
                .isEqualTo(com.rider.rideservice.model.EarlyDropTimeoutAction.ESCALATE);
        assertThat(settings.driverNearbyRadiusMeters("HYD", "org-a")).isEqualTo(400);
        assertThat(settings.waitingFreeMinutes("HYD", "org-a")).isEqualTo(5);
        assertThat(settings.waitingFreeMinutes("VJA", "org-a")).isZero();
        assertThat(settings.shareLinks("HYD", "org-a")).isEqualTo(new ShareLinkSettings("https://ride.example.com", 3, 5));
        assertThat(settings.shareLinks("HYD", "org-a").enabled()).isTrue();
    }

    @Test
    void serviceabilitySettings_readPerCityAndOrganization() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getBoolean(RideSettingKeys.SERVICEABILITY_ENFORCE, "HYD", "org-a", false)).thenReturn(true);
        when(client.getString(RideSettingKeys.DROP_OUTSIDE_AREA, "HYD", "org-a", "ALLOW")).thenReturn("block");
        when(client.getString(RideSettingKeys.DROP_OUTSIDE_AREA, "VJA", "org-a", "ALLOW")).thenReturn("nonsense");

        RideSettings settings = withClient(client);

        assertThat(settings.serviceabilityEnforced("HYD", "org-a")).isTrue();
        assertThat(settings.serviceabilityEnforced("HYD", "org-b")).isFalse();
        assertThat(settings.dropOutsideArea("HYD", "org-a")).isEqualTo(DropOutsideAreaPolicy.BLOCK);
        assertThat(settings.dropOutsideArea("VJA", "org-a")).isEqualTo(DropOutsideAreaPolicy.ALLOW);
    }
}
