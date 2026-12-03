package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.ConfigClient;
import com.rider.dispatchservice.dispatch.model.DispatchMode;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DispatchSettingsTest {

    private static final String CITY = "HYD";
    private static final String TENANT = "org-a";

    private final DispatchProperties properties = new DispatchProperties();

    @SuppressWarnings("unchecked")
    private DispatchSettings withClient(ConfigClient client) {
        ObjectProvider<ConfigClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new DispatchSettings(properties, provider);
    }

    /** A config client answering the catalogue defaults, with the radius values given. */
    private static ConfigClient radiusClient(String byVehicleJson, String radiiJson, BigDecimal maxPickupKm) {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(DispatchSettingKeys.SEARCH_RADII_KM_BY_VEHICLE_TYPE), any(), any(), any()))
                .thenReturn(byVehicleJson);
        when(client.getString(eq(DispatchSettingKeys.SEARCH_RADII_KM), any(), any(), any())).thenReturn(radiiJson);
        when(client.getDecimal(eq(DispatchSettingKeys.MAX_PICKUP_DISTANCE_KM), any(), any(), any()))
                .thenReturn(maxPickupKm);
        return client;
    }

    @Test
    void withoutLiveConfig_usesTheProperties() {
        DispatchSettings settings = new DispatchSettings(properties);

        assertThat(settings.offerTtlSeconds()).isEqualTo(20);
        assertThat(settings.maxRounds(CITY, TENANT)).isEqualTo(30);
        assertThat(settings.searchDeadlineSeconds(CITY, TENANT)).isEqualTo(420);
        assertThat(settings.emptyRoundRetrySeconds(CITY, TENANT)).isEqualTo(properties.getEmptyRoundRetrySeconds());
        assertThat(settings.acceptanceRateInfluenceKm(CITY, TENANT)).isEqualTo(2.0);
        assertThat(settings.effectiveBatchSize(CITY, TENANT)).isEqualTo(3);
        assertThat(settings.mode(CITY, TENANT)).isEqualTo(DispatchMode.BROADCAST);
    }

    @Test
    void withoutLiveConfig_newCitySettingsAreOffAndRadiiAreTheBuiltInSteps() {
        DispatchSettings settings = new DispatchSettings(properties);

        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(5.0, 10.0, 20.0);
        assertThat(settings.maxPickupDistanceKm(CITY, TENANT)).isEqualTo(20.0);
        assertThat(settings.restrictToCityDrivers(CITY, TENANT)).isFalse();
        assertThat(settings.maxPickupEtaMinutes(CITY, TENANT)).isZero();
        assertThat(settings.avgPickupSpeedKmph(CITY, TENANT)).isEqualTo(20.0);
        assertThat(settings.airportQueueEnabled(CITY, TENANT)).isFalse();
    }

    @Test
    void withLiveConfig_readsWithTheCityAndOrganizationAndPassesTheCatalogueDefaultsAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getInt(DispatchSettingKeys.OFFER_TTL_SECONDS, 20)).thenReturn(45);
        when(client.getInt(DispatchSettingKeys.BATCH_SIZE, CITY, TENANT, 3)).thenReturn(5);
        when(client.getInt(DispatchSettingKeys.MAX_ROUNDS, CITY, TENANT, 30)).thenReturn(4);
        when(client.getInt(DispatchSettingKeys.SEARCH_DEADLINE_SECONDS, CITY, TENANT, 420)).thenReturn(300);
        when(client.getDecimal(DispatchSettingKeys.ACCEPTANCE_RATE_INFLUENCE_KM, CITY, TENANT, BigDecimal.valueOf(2.0)))
                .thenReturn(new BigDecimal("1.5"));
        when(client.getString(DispatchSettingKeys.MODE, CITY, TENANT, "BROADCAST")).thenReturn("BROADCAST");
        when(client.getBoolean(DispatchSettingKeys.RESTRICT_TO_CITY_DRIVERS, CITY, TENANT, false)).thenReturn(true);
        when(client.getInt(DispatchSettingKeys.MAX_PICKUP_ETA_MINUTES, CITY, TENANT, 0)).thenReturn(12);
        when(client.getDecimal(DispatchSettingKeys.AVG_PICKUP_SPEED_KMPH, CITY, TENANT, BigDecimal.valueOf(20.0)))
                .thenReturn(new BigDecimal("30"));
        when(client.getBoolean(DispatchSettingKeys.AIRPORT_QUEUE_ENABLED, CITY, TENANT, false)).thenReturn(true);

        DispatchSettings settings = withClient(client);

        assertThat(settings.offerTtlSeconds()).isEqualTo(45);
        assertThat(settings.effectiveBatchSize(CITY, TENANT)).isEqualTo(5);
        assertThat(settings.maxRounds(CITY, TENANT)).isEqualTo(4);
        assertThat(settings.searchDeadlineSeconds(CITY, TENANT)).isEqualTo(300);
        assertThat(settings.acceptanceRateInfluenceKm(CITY, TENANT)).isEqualTo(1.5);
        assertThat(settings.restrictToCityDrivers(CITY, TENANT)).isTrue();
        assertThat(settings.maxPickupEtaMinutes(CITY, TENANT)).isEqualTo(12);
        assertThat(settings.avgPickupSpeedKmph(CITY, TENANT)).isEqualTo(30.0);
        assertThat(settings.airportQueueEnabled(CITY, TENANT)).isTrue();
    }

    @Test
    void tenantIsolation_eachOrganizationGetsItsOwnValue() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getBoolean(DispatchSettingKeys.RESTRICT_TO_CITY_DRIVERS, CITY, "org-a", false)).thenReturn(true);
        when(client.getBoolean(DispatchSettingKeys.RESTRICT_TO_CITY_DRIVERS, CITY, "org-b", false)).thenReturn(false);

        DispatchSettings settings = withClient(client);

        assertThat(settings.restrictToCityDrivers(CITY, "org-a")).isTrue();
        assertThat(settings.restrictToCityDrivers(CITY, "org-b")).isFalse();
    }

    @Test
    void sequentialModeFromConfig_forcesABatchOfOne() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(anyString(), any(), any(), anyString())).thenReturn("sequential");
        when(client.getInt(anyString(), any(), any(), anyInt())).thenReturn(5);

        assertThat(withClient(client).effectiveBatchSize(CITY, TENANT)).isEqualTo(1);
    }

    @Test
    void unknownModeFromConfig_fallsBackToThePropertyMode() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(eq(DispatchSettingKeys.MODE), any(), any(), anyString())).thenReturn("NOT_A_MODE");

        assertThat(withClient(client).mode(CITY, TENANT)).isEqualTo(DispatchMode.BROADCAST);
    }

    // ---- radius steps ------------------------------------------------------------------------------------------

    @Test
    void radius_byVehicleTypeEntryWinsOverTheGlobalSteps() {
        DispatchSettings settings = withClient(radiusClient("{\"BIKE\":[2,4,6],\"Cab Premium\":[3,6]}",
                "[5,10,15]", new BigDecimal("20")));

        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(2.0, 4.0, 6.0);
        assertThat(settings.searchRadiiKm(VehicleTypeCodes.CAB_PREMIUM, null, CITY, TENANT)).containsExactly(3.0, 6.0);
    }

    @Test
    void radius_vehicleTypeNotListedOrUnknown_usesTheGlobalSteps() {
        DispatchSettings settings = withClient(radiusClient("{\"BIKE\":[2,4,6],\"HOVERCRAFT\":[1]}", "[5,10,15]",
                new BigDecimal("20")));

        assertThat(settings.searchRadiiKm(VehicleTypeCodes.AUTO, null, CITY, TENANT)).containsExactly(5.0, 10.0, 15.0);
        assertThat(settings.searchRadiiKm(null, null, CITY, TENANT)).containsExactly(5.0, 10.0, 15.0);
    }

    @Test
    void radius_invalidByVehicleJson_fallsBackToTheGlobalSteps() {
        assertThat(withClient(radiusClient("{not json", "[4,8]", new BigDecimal("20")))
                .searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(4.0, 8.0);
        assertThat(withClient(radiusClient("[1,2]", "[4,8]", new BigDecimal("20")))
                .searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(4.0, 8.0);
        // the entry for the ride's vehicle type breaks the rules (descending)
        assertThat(withClient(radiusClient("{\"BIKE\":[6,4]}", "[4,8]", new BigDecimal("20")))
                .searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(4.0, 8.0);
    }

    @Test
    void radius_invalidOrMissingGlobalSteps_fallBackToTheBuiltInSteps() {
        for (String invalid : new String[]{null, "", "nope", "{}", "[]", "[1,2,3,4,5,6,7]", "[0.2,1]", "[5,60]",
                "[10,5]", "[5,5]", "[\"5\"]"}) {
            assertThat(withClient(radiusClient("{}", invalid, new BigDecimal("20")))
                    .searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).as("value %s", invalid)
                    .containsExactly(DispatchConstants.SEARCH_RADII_KM);
        }
    }

    @Test
    void radius_everyStepIsCappedAtTheMaxPickupDistanceAndRepeatsAreDropped() {
        DispatchSettings settings = withClient(radiusClient("{}", "[5,10,20,30]", new BigDecimal("12")));

        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(5.0, 10.0, 12.0);
    }

    @Test
    void radius_aRequestedRadiusIsUsedAloneAndCapped() {
        DispatchSettings settings = withClient(radiusClient("{\"BIKE\":[2,4,6]}", "[5,10]", new BigDecimal("15")));

        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, 8.0, CITY, TENANT)).containsExactly(8.0);
        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, 40.0, CITY, TENANT)).containsExactly(15.0);
        // a radius that is not positive is no request at all
        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, 0.0, CITY, TENANT)).containsExactly(2.0, 4.0, 6.0);
    }

    @Test
    void radius_invalidMaxPickupDistance_usesTheCatalogueDefault() {
        DispatchSettings settings = withClient(radiusClient("{}", "[5,10,40]", BigDecimal.ZERO));

        assertThat(settings.maxPickupDistanceKm(CITY, TENANT)).isEqualTo(20.0);
        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, null, CITY, TENANT)).containsExactly(5.0, 10.0, 20.0);
    }

    @Test
    void radius_readsTheCityValueWithTheCatalogueDefaultsAsFallback() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getString(DispatchSettingKeys.SEARCH_RADII_KM_BY_VEHICLE_TYPE, CITY, TENANT, "{}")).thenReturn("{}");
        when(client.getString(DispatchSettingKeys.SEARCH_RADII_KM, CITY, TENANT, "[5.0, 10.0, 20.0]"))
                .thenReturn("[3, 6]");
        when(client.getDecimal(DispatchSettingKeys.MAX_PICKUP_DISTANCE_KM, CITY, TENANT, BigDecimal.valueOf(20.0)))
                .thenReturn(new BigDecimal("20"));

        assertThat(withClient(client).searchRadiiKm(VehicleTypeCodes.AUTO, null, CITY, TENANT)).containsExactly(3.0, 6.0);
    }

    @Test
    void nullValuesFromTheClient_areTreatedAsMissing() {
        ConfigClient client = mock(ConfigClient.class);
        when(client.getDecimal(anyString(), isNull(), isNull(), any())).thenReturn(null);
        when(client.getBoolean(anyString(), isNull(), isNull(), anyBoolean())).thenReturn(false);

        DispatchSettings settings = withClient(client);

        assertThat(settings.avgPickupSpeedKmph(null, null)).isEqualTo(20.0);
        assertThat(settings.maxPickupDistanceKm(null, null)).isEqualTo(20.0);
        assertThat(settings.searchRadiiKm(VehicleTypeCodes.BIKE, null, null, null)).containsExactly(5.0, 10.0, 20.0);
    }
}
