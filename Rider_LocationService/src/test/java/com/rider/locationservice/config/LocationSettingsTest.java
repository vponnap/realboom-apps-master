package com.rider.locationservice.config;

import com.railcab.configclient.ConfigClient;
import com.rider.locationservice.geo.GeoIndexProperties;
import com.rider.locationservice.geo.LocationFilterProperties;
import com.rider.locationservice.location.heartbeat.HeartbeatProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocationSettingsTest {

    private final HeartbeatProperties heartbeat = new HeartbeatProperties();
    private final GeoIndexProperties geo = new GeoIndexProperties();
    private final LocationFilterProperties filter = new LocationFilterProperties();

    @SuppressWarnings("unchecked")
    private LocationSettings withClient(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new LocationSettings(heartbeat, geo, filter, provider);
    }

    @Test
    void withoutLiveConfig_usesTheProperties() {
        LocationSettings settings = new LocationSettings(heartbeat, geo, filter);

        assertThat(settings.heartbeatStaleAfterSeconds()).isEqualTo(180);
        assertThat(settings.surgeRadiusKm()).isEqualTo(2.0);
        assertThat(settings.maxPlausibleSpeedKmh()).isEqualTo(150.0);
    }

    @Test
    void withLiveConfig_usesTheConfigValuesAndPassesThePropertyAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getDuration(eq(LocationSettingKeys.HEARTBEAT_STALE_AFTER_SECONDS), eq(Duration.ofSeconds(180))))
                .thenReturn(Duration.ofSeconds(240));
        when(client.getDecimal(eq(LocationSettingKeys.SURGE_RADIUS_KM), eq(BigDecimal.valueOf(2.0))))
                .thenReturn(new BigDecimal("3.5"));
        when(client.getInt(eq(LocationSettingKeys.MAX_PLAUSIBLE_SPEED_KMH), eq(150))).thenReturn(120);

        LocationSettings settings = withClient(client);

        assertThat(settings.heartbeatStaleAfterSeconds()).isEqualTo(240);
        assertThat(settings.surgeRadiusKm()).isEqualTo(3.5);
        assertThat(settings.maxPlausibleSpeedKmh()).isEqualTo(120.0);
    }

    @Test
    void noClientAvailable_fallsBackToTheProperties() {
        assertThat(withClient(null).heartbeatStaleAfterSeconds()).isEqualTo(180);
    }

    @Test
    void nearbyDisplayRadius_withoutLiveConfig_isTheExistingDefaultRadius() {
        assertThat(new LocationSettings(heartbeat, geo, filter).nearbyDisplayRadiusKm("HYD", "org-a")).isEqualTo(2.0);
    }

    @Test
    void nearbyDisplayRadius_isReadForTheCityAndOrganization_withTheCatalogueDefaultAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getDecimal(LocationSettingKeys.NEARBY_DISPLAY_RADIUS_KM, "HYD", "org-a", new BigDecimal("3")))
                .thenReturn(new BigDecimal("1.5"));
        when(client.getDecimal(LocationSettingKeys.NEARBY_DISPLAY_RADIUS_KM, null, "org-b", new BigDecimal("3")))
                .thenReturn(new BigDecimal("4"));
        when(client.getDecimal(LocationSettingKeys.NEARBY_DISPLAY_RADIUS_KM, "BAD", "org-a", new BigDecimal("3")))
                .thenReturn(BigDecimal.ZERO);

        LocationSettings settings = withClient(client);

        assertThat(settings.nearbyDisplayRadiusKm("HYD", "org-a")).isEqualTo(1.5);
        assertThat(settings.nearbyDisplayRadiusKm(null, "org-b")).isEqualTo(4.0);
        assertThat(settings.nearbyDisplayRadiusKm("BAD", "org-a")).isEqualTo(3.0);
        // nothing stubbed: the mock answers null, which also falls back to the catalogue default
        assertThat(settings.nearbyDisplayRadiusKm("VJA", "org-a")).isEqualTo(3.0);
    }
}
