package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.LocationServiceClient;
import com.rider.dispatchservice.client.NmsServiceClient;
import com.rider.dispatchservice.client.PricingServiceClient;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.NearbyDriverLocation;
import com.rider.dispatchservice.client.dto.PricingGeoZone;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.dto.OfferBatchResponse;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.repository.DispatchSearchRepository;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * City service areas in the dispatch engine (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md 7.5), against real
 * repositories on H2: the ride's city on the search, city radius steps, city-driver restriction, pickup-ETA filter,
 * airport queue (and a Pricing outage), the assign body, and organization isolation of the settings. Live config is
 * a fake {@link ConfigClient} answering from a map, else the fallback the caller passes (the catalogue default).
 */
@SpringBootTest(properties = {
        "rider.outbox.enabled=false",
        "rider.dispatch.offer-sweep-initial-delay-ms=3600000"
})
class DispatchCityIntegrationTest {

    private static final String RIDE = "ride-city-1";
    private static final String CITY = "HYD";
    private static final String ORG_A = "org-a";
    private static final String ORG_B = "org-b";
    private static final double PICKUP_LAT = 12.9;
    private static final double PICKUP_LNG = 77.6;

    /** Setting values by {@code key|city|tenant} (or {@code key} for every city and organization). */
    static final Map<String, Object> VALUES = new ConcurrentHashMap<>();

    @TestConfiguration
    static class LiveConfig {
        @Bean
        ConfigClient configClient() {
            return mock(ConfigClient.class, DispatchCityIntegrationTest::answer);
        }
    }

    /** getX(key, fallback) or getX(key, city, tenant, fallback): the stored value, else the fallback. */
    private static Object answer(InvocationOnMock call) {
        Object[] args = call.getArguments();
        if (!call.getMethod().getName().startsWith("get") || args.length == 0) {
            return null;
        }
        Object fallback = args[args.length - 1];
        String key = (String) args[0];
        if (args.length == 4) {
            Object scoped = VALUES.get(key + "|" + args[1] + "|" + args[2]);
            if (scoped != null) {
                return scoped;
            }
        }
        return VALUES.getOrDefault(key, fallback);
    }

    @Autowired private DispatchService dispatchService;
    @Autowired private DriverRepository driverRepository;
    @Autowired private DispatchSearchRepository searchRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private QueueZoneDirectory queueZoneDirectory;

    @MockBean private LocationServiceClient locationServiceClient;
    @MockBean private RideServiceClient rideServiceClient;
    @MockBean private NmsServiceClient nmsServiceClient;
    @MockBean private DriverCacheService driverCacheService;
    @MockBean private DriverAcceptanceRateService acceptanceRateService;
    @MockBean private PricingServiceClient pricingServiceClient;
    @MockBean private CityLocator cityLocator;

    private final Map<String, DriverEntity> drivers = new LinkedHashMap<>();

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM driver_ride_request_events");
        jdbc.update("DELETE FROM dispatch_search");
        jdbc.update("DELETE FROM drivers");
        VALUES.clear();
        drivers.clear();
        queueZoneDirectory.invalidateAll();
        RideDetails ride = new RideDetails();
        ride.setId(RIDE);
        ride.setStatus("SEARCHING");
        ride.setPickupLat(PICKUP_LAT);
        ride.setPickupLng(PICKUP_LNG);
        ride.setVehicleType(VehicleTypeCodes.CAB_ECONOMY);
        when(rideServiceClient.getRide(RIDE)).thenReturn(ride);
        when(driverCacheService.findAvailable(any()))
                .thenAnswer(call -> new java.util.HashSet<>(call.<List<String>>getArgument(0)));
        when(driverCacheService.findAllById(any())).thenAnswer(call -> {
            Map<String, DriverEntity> found = new HashMap<>();
            for (String id : call.<List<String>>getArgument(0)) {
                if (drivers.containsKey(id)) {
                    found.put(id, drivers.get(id));
                }
            }
            return found;
        });
        when(acceptanceRateService.getRates(any())).thenReturn(Map.of());
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any()))
                .thenReturn(List.of());
    }

    /** A driver at {@code distanceKm} from the pickup, at the given point. */
    private NearbyDriverLocation driver(String id, String city, String tenant, double distanceKm, double lat, double lng,
                                        LocalDateTime availableSince) {
        DriverEntity entity = DriverEntity.builder().id(id).name(id).city(city).tenantId(tenant)
                .status(DriverStatus.AVAILABLE).isDriverOnline(true).updatedAt(availableSince).build();
        driverRepository.save(entity);
        drivers.put(id, entity);
        NearbyDriverLocation location = new NearbyDriverLocation();
        location.setDriverId(id);
        location.setLatitude(lat);
        location.setLongitude(lng);
        location.setDistanceKm(distanceKm);
        return location;
    }

    private NearbyDriverLocation driver(String id, String city, double distanceKm) {
        return driver(id, city, ORG_A, distanceKm, PICKUP_LAT + distanceKm / 100, PICKUP_LNG, null);
    }

    private void nearby(NearbyDriverLocation... locations) {
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any()))
                .thenReturn(List.of(locations));
    }

    private static SearchDispatchRequest request(String tenant, String cityCode) {
        SearchDispatchRequest request = new SearchDispatchRequest();
        request.setTenantId(tenant);
        request.setCityCode(cityCode);
        return request;
    }

    private static void set(String key, String city, String tenant, Object value) {
        VALUES.put(key + "|" + city + "|" + tenant, value);
    }

    private static ServiceArea area(String code) {
        return new ServiceArea(code, code, "METRO", "Asia/Kolkata", "LIVE", new GeoPoint(PICKUP_LAT, PICKUP_LNG),
                30.0, List.of(), ORG_A);
    }

    // ---- the ride's city ------------------------------------------------------------------------------------------

    @Test
    void cityCodeOfTheRequestIsStoredNormalizedOnTheSearch() {
        dispatchService.searchAndOffer(RIDE, request(ORG_A, " hyd "));

        assertThat(searchRepository.findById(RIDE).orElseThrow().getCityCode()).isEqualTo(CITY);
        verify(cityLocator, never()).locate(anyDouble(), anyDouble(), any());
    }

    @Test
    void withoutACityCode_theCityIsFoundFromThePickupForTheRideOrganization() {
        when(cityLocator.locate(PICKUP_LAT, PICKUP_LNG, ORG_A)).thenReturn(CityLookup.found(area(CITY)));

        dispatchService.searchAndOffer(RIDE, request(ORG_A, null));

        assertThat(searchRepository.findById(RIDE).orElseThrow().getCityCode()).isEqualTo(CITY);
    }

    @Test
    void pickupOutsideEveryCityOrConfigUnknown_leavesTheSearchWithoutACity() {
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());

        dispatchService.searchAndOffer(RIDE, request(ORG_A, null));

        assertThat(searchRepository.findById(RIDE).orElseThrow().getCityCode()).isNull();
    }

    // ---- radius steps and organizations --------------------------------------------------------------------------

    @Test
    void cityRadiusStepsOfTheRideOrganizationAreSearchedInOrder() {
        set(DispatchSettingKeys.SEARCH_RADII_KM, CITY, ORG_A, "[2, 4]");

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        assertThat(response.getOfferedDriverIds()).isEmpty();
        verify(locationServiceClient).findNearbyDrivers(eq(PICKUP_LAT), eq(PICKUP_LNG), eq(2.0), any(), any());
        verify(locationServiceClient).findNearbyDrivers(eq(PICKUP_LAT), eq(PICKUP_LNG), eq(4.0), any(), any());
        verify(locationServiceClient, never()).findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), any());
    }

    @Test
    void tenantIsolation_anotherOrganizationInTheSameCityKeepsTheDefaultSteps() {
        set(DispatchSettingKeys.SEARCH_RADII_KM, CITY, ORG_A, "[2, 4]");

        dispatchService.searchAndOffer(RIDE, request(ORG_B, CITY));

        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), any());
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(20.0), any(), any());
        verify(locationServiceClient, never()).findNearbyDrivers(anyDouble(), anyDouble(), eq(2.0), any(), any());
    }

    @Test
    void vehicleTypeStepsAndTheCapApply() {
        set(DispatchSettingKeys.SEARCH_RADII_KM_BY_VEHICLE_TYPE, CITY, ORG_A, "{\"CAB_ECONOMY\":[3, 9, 30]}");
        set(DispatchSettingKeys.MAX_PICKUP_DISTANCE_KM, CITY, ORG_A, new BigDecimal("12"));

        dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(3.0), any(), any());
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(9.0), any(), any());
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(12.0), any(), any());
        verify(locationServiceClient, never()).findNearbyDrivers(anyDouble(), anyDouble(), eq(30.0), any(), any());
    }

    // ---- candidate filters ---------------------------------------------------------------------------------------

    @Test
    void restrictToCityDrivers_offersOnlyDriversOfTheRideCity() {
        set(DispatchSettingKeys.RESTRICT_TO_CITY_DRIVERS, CITY, ORG_A, true);
        nearby(driver("d1", "Hyd ", 1), driver("d2", "BLR", 2), driver("d3", null, 3));

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        assertThat(response.getOfferedDriverIds()).containsExactly("d1");
    }

    @Test
    void restrictToCityDrivers_offWhenNotSet_everyoneIsACandidate() {
        set(DispatchSettingKeys.BATCH_SIZE, CITY, ORG_A, 5);
        nearby(driver("d1", "Hyd", 1), driver("d2", "BLR", 2), driver("d3", null, 3));

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        assertThat(response.getOfferedDriverIds()).containsExactlyInAnyOrder("d1", "d2", "d3");
    }

    @Test
    void restrictToCityDrivers_aRideWithoutACityFindsNoDriver() {
        VALUES.put(DispatchSettingKeys.RESTRICT_TO_CITY_DRIVERS, true);
        nearby(driver("d1", "HYD", 1));

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, null));

        assertThat(response.getOfferedDriverIds()).isEmpty();
    }

    @Test
    void maxPickupEta_skipsDriversTooFarForTheAverageSpeed() {
        set(DispatchSettingKeys.BATCH_SIZE, CITY, ORG_A, 5);
        set(DispatchSettingKeys.MAX_PICKUP_ETA_MINUTES, CITY, ORG_A, 6);
        set(DispatchSettingKeys.AVG_PICKUP_SPEED_KMPH, CITY, ORG_A, new BigDecimal("30"));
        // 30 km/h: 3 km = 6 min (allowed), 4 km = 8 min (skipped)
        nearby(driver("d1", null, 1), driver("d3", null, 3), driver("d4", null, 4));

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        assertThat(response.getOfferedDriverIds()).containsExactlyInAnyOrder("d1", "d3");
    }

    @Test
    void maxPickupEta_withASpeedThatIsNotPositive_isIgnored() {
        set(DispatchSettingKeys.BATCH_SIZE, CITY, ORG_A, 5);
        set(DispatchSettingKeys.MAX_PICKUP_ETA_MINUTES, CITY, ORG_A, 1);
        set(DispatchSettingKeys.AVG_PICKUP_SPEED_KMPH, CITY, ORG_A, BigDecimal.ZERO);
        nearby(driver("d1", null, 1), driver("d4", null, 4));

        assertThat(dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY)).getOfferedDriverIds())
                .containsExactlyInAnyOrder("d1", "d4");
    }

    // ---- airport queue -------------------------------------------------------------------------------------------

    private static PricingGeoZone airport(boolean queueEnabled) {
        double d = 0.01;
        return new PricingGeoZone("z1", "Airport", "AIRPORT", CITY, List.of(
                List.of(PICKUP_LAT - d, PICKUP_LNG - d), List.of(PICKUP_LAT - d, PICKUP_LNG + d),
                List.of(PICKUP_LAT + d, PICKUP_LNG + d), List.of(PICKUP_LAT + d, PICKUP_LNG - d)), queueEnabled, true);
    }

    /** d1 closest but outside the zone; d2 and d3 inside, d3 available the longest. */
    private void queueDrivers() {
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 9, 0);
        nearby(driver("d1", null, ORG_A, 0.8, PICKUP_LAT + 0.05, PICKUP_LNG, base.minusHours(5)),
                driver("d2", null, ORG_A, 1.5, PICKUP_LAT + 0.005, PICKUP_LNG, base.plusMinutes(20)),
                driver("d3", null, ORG_A, 2.5, PICKUP_LAT - 0.005, PICKUP_LNG, base));
        set(DispatchSettingKeys.BATCH_SIZE, CITY, ORG_A, 1);
    }

    @Test
    void airportQueue_pickupInAQueueZone_offersTheLongestWaitingDriverInTheZoneFirst() {
        set(DispatchSettingKeys.AIRPORT_QUEUE_ENABLED, CITY, ORG_A, true);
        when(pricingServiceClient.findGeoZones(CITY, ORG_A)).thenReturn(List.of(airport(true)));
        queueDrivers();

        assertThat(dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY)).getOfferedDriverIds())
                .containsExactly("d3");
    }

    @Test
    void airportQueue_off_keepsTheNormalRankingAndDoesNotCallPricing() {
        when(pricingServiceClient.findGeoZones(any(), any())).thenReturn(List.of(airport(true)));
        queueDrivers();

        assertThat(dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY)).getOfferedDriverIds())
                .containsExactly("d1");
        verify(pricingServiceClient, never()).findGeoZones(any(), any());
    }

    @Test
    void airportQueue_zoneWithoutQueue_keepsTheNormalRanking() {
        set(DispatchSettingKeys.AIRPORT_QUEUE_ENABLED, CITY, ORG_A, true);
        when(pricingServiceClient.findGeoZones(CITY, ORG_A)).thenReturn(List.of(airport(false)));
        queueDrivers();

        assertThat(dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY)).getOfferedDriverIds())
                .containsExactly("d1");
    }

    @Test
    void airportQueue_pricingOutage_offersByTheNormalRankingAndTheSearchGoesOn() {
        set(DispatchSettingKeys.AIRPORT_QUEUE_ENABLED, CITY, ORG_A, true);
        when(pricingServiceClient.findGeoZones(anyString(), anyString())).thenThrow(new DownstreamUnavailableException(
                "pricing-service", DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));
        queueDrivers();

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        assertThat(response.getOfferedDriverIds()).containsExactly("d1");
        assertThat(response.getSearchStatus()).isEqualTo("ACTIVE");
    }

    // ---- assignment ----------------------------------------------------------------------------------------------

    @Test
    void accept_sendsTheAcceptedDriversPickupDistanceToRide() {
        nearby(driver("d1", null, 1.25), driver("d2", null, 2.5));
        dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        dispatchService.acceptOffer(RIDE, "d2");

        verify(rideServiceClient, times(1)).assignDriver(RIDE, "d2", 2.5);
    }

    @Test
    void accept_ofAnOfferWithoutAStoredDistance_sendsNoDistance() {
        nearby(driver("d1", null, 1.0));
        dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));
        jdbc.update("UPDATE driver_ride_request_events SET distance_km = NULL");

        dispatchService.acceptOffer(RIDE, "d1");

        verify(rideServiceClient, times(1)).assignDriver(eq(RIDE), eq("d1"), isNull());
    }

    @Test
    void settingsOfTheRideAreReadWithItsOrganizationOnEveryRound() {
        set(DispatchSettingKeys.MAX_ROUNDS, CITY, ORG_A, 1);
        List<NearbyDriverLocation> none = new ArrayList<>();
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any()))
                .thenReturn(none);

        OfferBatchResponse response = dispatchService.searchAndOffer(RIDE, request(ORG_A, CITY));

        // one round allowed for this city and organization: the empty first round ends the search
        assertThat(response.getSearchStatus()).isEqualTo("EXHAUSTED");
    }
}
