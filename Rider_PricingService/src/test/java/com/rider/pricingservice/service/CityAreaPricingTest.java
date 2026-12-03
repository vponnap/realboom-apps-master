package com.rider.pricingservice.service;



import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.shared.money.Money;
import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.ServiceArea;
import com.rider.pricingservice.config.PricingSettingKeys;
import com.rider.pricingservice.config.PricingSettings;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.SurgeSettingsEmbeddable;
import com.rider.pricingservice.domain.ZoneType;
import com.rider.pricingservice.dto.FareEstimateRequest;
import com.rider.pricingservice.dto.FareEstimateResponse;
import com.rider.pricingservice.dto.QuoteVerifyRequest;
import com.rider.pricingservice.dto.QuoteVerifyResponse;
import com.rider.pricingservice.repository.FareConfigRepository;
import com.rider.pricingservice.repository.GeoZoneRepository;
import com.rider.pricingservice.security.FareQuoteProperties;
import com.rider.pricingservice.security.FareQuoteService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.rider.pricingservice.service.CityPricingFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The 7.6 estimate pipeline end to end, with real settings, zone matching, quote signing and fee arithmetic; only the
 * repositories and the city locator are mocked. Card BIKE: base 20, 10/km, 1/min, minimum 30. Trip 5 km, 10 min, so
 * the plain subtotal is 20 + 50 + 10 = 80.
 */
class CityAreaPricingTest {

    /** 2026-01-01T17:00Z = 22:30 in Asia/Kolkata (night there), 17:00 in UTC (day). */
    private static final Instant EVENING_UTC = Instant.parse("2026-01-01T17:00:00Z");

    private FareConfigRepository cards;
    private GeoZoneRepository zoneRepo;
    private CityLocator locator;
    private Map<String, Object> values;
    private FareQuoteService quotes;
    private FareCalculationService service;
    private ServiceArea hyd;

    @BeforeEach
    void setUp() {
        cards = mock(FareConfigRepository.class);
        zoneRepo = mock(GeoZoneRepository.class);
        locator = mock(CityLocator.class);
        values = settings();
        hyd = hyderabad("Asia/Kolkata", "LIVE", "org-a");
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(hyd));
        when(locator.byCode(eq("HYD"), any())).thenReturn(Optional.of(hyd));
        when(cards.findActiveFor(any(), any())).thenCallRealMethod();
        when(cards.findActiveFor(any())).thenCallRealMethod();
        when(cards.findActiveByTenantAndCity(any(), any())).thenReturn(Optional.empty());
        when(cards.findActiveByTenant(any())).thenReturn(Optional.empty());
        when(zoneRepo.findActiveForTenant(any())).thenReturn(List.of());
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC)); // 11:30 IST: day
        callerIs("SERVICE", "org-a");
    }

    @AfterEach
    void tearDown() {
        noCaller();
    }

    private void build(Clock clock) {
        ConfigClient client = configClient(values);
        FareQuoteProperties props = new FareQuoteProperties();
        PricingSettings settings = new PricingSettings(props, client);
        quotes = new FareQuoteService(props, settings);
        FareConfigCacheProperties cacheProps = new FareConfigCacheProperties();
        cacheProps.setEnabled(false);
        service = new FareCalculationService(cards, new SurgeService(), quotes,
                new FareConfigCache(cacheProps, clock), new CityResolver(locator),
                new GeoZoneCatalog(zoneRepo, cacheProps, clock), settings, new LongPickupFeeService(settings, new MoneyProperties()), clock,
                new MoneyProperties());
    }

    private static FareEstimateRequest trip(double dropLat, double dropLng) {
        FareEstimateRequest r = new FareEstimateRequest();
        r.setVehicleType("BIKE");
        r.setDistanceKm(5.0);
        r.setDurationMinutes(10.0);
        r.setPickupLat(PICKUP_LAT);
        r.setPickupLng(PICKUP_LNG);
        r.setDropLat(dropLat);
        r.setDropLng(dropLng);
        return r;
    }

    private void cityCard(String tenant, String city, FareConfigEntity card) {
        when(cards.findActiveByTenantAndCity(tenant, city)).thenReturn(Optional.of(card));
    }

    private void defaultCard(String tenant, FareConfigEntity card) {
        when(cards.findActiveByTenant(tenant)).thenReturn(Optional.of(card));
    }

    private GeoZoneEntity pickupZone() {
        GeoZoneEntity z = zone("p", "HYD", pickupSquare(), ZoneType.HIGH_DEMAND, 1);
        z.setBaseFareOverride(new BigDecimal("30"));
        z.setPerKmOverride(new BigDecimal("12"));
        z.setPickupFee(new BigDecimal("50"));
        z.setDropFee(new BigDecimal("999"));
        return z;
    }

    private GeoZoneEntity airportZone() {
        GeoZoneEntity z = zone("air", "HYD", airportSquare(), ZoneType.AIRPORT, 5);
        z.setPickupFee(new BigDecimal("888"));
        z.setDropFee(new BigDecimal("70"));
        return z;
    }

    // ── rate card by city ────────────────────────────────────────────────────

    @Test
    void cityCardIsUsedForTheLocatedCity() {
        cityCard("org-a", "HYD", card("hyd", "org-a", "HYD", "20", "10", "1", "30", 0));
        defaultCard("org-a", card("def", "org-a", null, "99", "99", "9", "30", 0));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getCityCode()).isEqualTo("HYD");
        assertThat(r.getFareConfigCityCode()).isEqualTo("HYD");
        assertThat(r.getServiceable()).isTrue();
        assertThat(r.getTotal().value()).isEqualByComparingTo("80.00");
        assertThat(r.getDropInsideArea()).isTrue();
        assertThat(r.getOutsideAreaKm()).isZero();
    }

    @Test
    void cityWithoutItsOwnCardFallsBackToTheDefaultCard() {
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getCityCode()).isEqualTo("HYD");
        assertThat(r.getFareConfigCityCode()).isNull();
        assertThat(r.getTotal().value()).isEqualByComparingTo("80.00");
    }

    @Test
    void noCardAtAllUsesTheBuiltInFallbackRates() {
        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        // BIKE fallback: 15 + 5*8 + 10*1 = 65
        assertThat(r.getTotal().value()).isEqualByComparingTo("65.00");
        assertThat(r.getFareConfigCityCode()).isNull();
    }

    @Test
    void anotherOrganizationsCityCardIsNeverUsed() {
        cityCard("org-a", "HYD", card("hyd-a", "org-a", "HYD", "500", "10", "1", "30", 0));
        when(cards.findActiveByTenant(null)).thenReturn(Optional.of(card("shared", null, null, "20", "10", "1", "30", 0)));
        callerIs("SERVICE", "org-b");

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getBaseFare().value()).isEqualByComparingTo("20.00");
        verify(cards, never()).findActiveByTenantAndCity("org-a", "HYD");
    }

    @Test
    void requestedCityWinsOverTheLocatedOne() {
        ServiceArea vij = new ServiceArea("VIJ", "Vijayawada", "TIER_2", "Asia/Kolkata", "LIVE",
                CityPricingFixture.HYD_CENTER, 50.0, List.of(), "org-a");
        when(locator.byCode(eq("VIJ"), any())).thenReturn(Optional.of(vij));
        cityCard("org-a", "VIJ", card("vij", "org-a", "VIJ", "11", "10", "1", "30", 0));
        FareEstimateRequest req = trip(AIRPORT_LAT, AIRPORT_LNG);
        req.setCityCode(" vij ");

        FareEstimateResponse r = service.estimate(req);

        assertThat(r.getCityCode()).isEqualTo("VIJ");
        assertThat(r.getFareConfigCityCode()).isEqualTo("VIJ");
        assertThat(r.getBaseFare().value()).isEqualByComparingTo("11.00");
    }

    @Test
    void unknownCityPricesWithTheDefaultCardAndNeverSaysNotServiceable() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));

        FareEstimateResponse r = service.estimate(trip(FAR_LAT, FAR_LNG));

        assertThat(r.getCityCode()).isNull();
        assertThat(r.getServiceable()).isNull();
        assertThat(r.getDropInsideArea()).isNull();
        assertThat(r.getOutsideAreaKm()).isNull();
        assertThat(r.isPickupAllowed()).isTrue();
        assertThat(r.getTotal().value()).isEqualByComparingTo("80.00");
    }

    @Test
    void pickupOutsideEveryCityIsNotServiceable() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getServiceable()).isFalse();
        assertThat(r.getCityCode()).isNull();
    }

    @Test
    void pausedCityIsNotServiceable() {
        when(locator.locate(anyDouble(), anyDouble(), any()))
                .thenReturn(CityLookup.found(hyderabad("Asia/Kolkata", "PAUSED", "org-a")));

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getServiceable()).isFalse();
    }

    // ── zones ────────────────────────────────────────────────────────────────

    @Test
    void zonesAreIgnoredWhileTheSwitchIsOff() {
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(pickupZone(), airportZone()));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getPickupZoneId()).isNull();
        assertThat(r.getDropZoneId()).isNull();
        assertThat(r.getZonePickupFee().value()).isEqualByComparingTo("0");
        assertThat(r.getTotal().value()).isEqualByComparingTo("80.00");
        verify(zoneRepo, never()).findActiveForTenant(any());
    }

    @Test
    void zonesOnApplyOverrideSurgeAndUnsurgedFeesInOrder() {
        values.put(PricingSettingKeys.ZONES_ENABLED + "|HYD", true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));
        GeoZoneEntity pickup = pickupZone();
        pickup.setSurgeMultiplier(new BigDecimal("1.50"));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(pickup, airportZone()));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        // override: 30 + 5*12 + 10*1 = 100; surge 1.5 -> 150; + pickup fee 50 + airport drop fee 70 (fees not surged)
        assertThat(r.getBaseFare().value()).isEqualByComparingTo("30.00");
        assertThat(r.getDistanceCharge().value()).isEqualByComparingTo("60.00");
        assertThat(r.getSubtotal().value()).isEqualByComparingTo("100.00");
        assertThat(r.getSurgeMultiplier()).isEqualTo(1.5);
        assertThat(r.getSurgeAmount().value()).isEqualByComparingTo("50.00");
        assertThat(r.getZonePickupFee().value()).isEqualByComparingTo("50.00");
        assertThat(r.getZoneDropFee().value()).isEqualByComparingTo("70.00");
        assertThat(r.getTotal().value()).isEqualByComparingTo("270.00");
        assertThat(r.getPickupZoneId()).isEqualTo("p");
        assertThat(r.getPickupZoneType()).isEqualTo("HIGH_DEMAND");
        assertThat(r.getDropZoneId()).isEqualTo("air");
        assertThat(r.getDropZoneName()).isEqualTo("Zone air");
        assertThat(r.getDropZoneType()).isEqualTo("AIRPORT");
        assertThat(r.isPickupAllowed()).isTrue();
    }

    @Test
    void surgeIsTheHigherOfTheCardAndTheZone() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        FareConfigEntity card = card("def", "org-a", null, "20", "10", "1", "30", 0);
        SurgeSettingsEmbeddable surge = new SurgeSettingsEmbeddable();
        surge.setMaxSurgeMultiplier(2.0);
        surge.setTriggerDriverCountBelow(5);
        surge.setTriggerRideRequestsAbove(10);
        card.setSurgeSettings(surge);
        defaultCard("org-a", card);
        GeoZoneEntity pickup = zone("p", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        pickup.setSurgeMultiplier(new BigDecimal("1.20"));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(pickup));
        FareEstimateRequest busy = trip(AIRPORT_LAT, AIRPORT_LNG);
        busy.setNearbyDriverCount(1);
        busy.setPendingRideRequestCount(20);

        assertThat(service.estimate(busy).getSurgeMultiplier()).isEqualTo(2.0);
        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getSurgeMultiplier()).isEqualTo(1.2);
    }

    @Test
    void expiredZoneSurgeIsIgnored() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        GeoZoneEntity pickup = zone("p", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        pickup.setSurgeMultiplier(new BigDecimal("3.00"));
        pickup.setSurgeExpiresAt(Instant.parse("2026-01-01T05:59:59Z"));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(pickup));

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getSurgeMultiplier()).isEqualTo(1.0);
    }

    @Test
    void minimumFareFloorsTheTotalAfterTheFees() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "300", 0));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(airportZone()));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        // 80 + 70 = 150 < 300 minimum
        assertThat(r.getZoneDropFee().value()).isEqualByComparingTo("70.00");
        assertThat(r.getTotal().value()).isEqualByComparingTo("300.00");
    }

    @Test
    void overlappingZonesAreDecidedByPriority() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        GeoZoneEntity low = zone("low", "HYD", pickupSquare(), ZoneType.MALL, 1);
        low.setPickupFee(new BigDecimal("5"));
        GeoZoneEntity high = zone("high", "HYD", square(17.30, 78.40, 17.50, 78.60), ZoneType.RAILWAY_STATION, 9);
        high.setPickupFee(new BigDecimal("15"));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(low, high));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getPickupZoneId()).isEqualTo("high");
        assertThat(r.getZonePickupFee().value()).isEqualByComparingTo("15.00");
    }

    @Test
    void aZoneLimitedToOtherVehicleTypesDoesNotApply() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        GeoZoneEntity autoOnly = pickupZone();
        autoOnly.setVehicleTypes(new java.util.ArrayList<>(List.of("AUTO")));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(autoOnly));

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getPickupZoneId()).isNull();

        FareEstimateRequest auto = trip(AIRPORT_LAT, AIRPORT_LNG);
        auto.setVehicleType("AUTO");
        assertThat(service.estimate(auto).getPickupZoneId()).isEqualTo("p");
    }

    @Test
    void restrictedZoneOrPickupsOffRefusePickupButStillPrice() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        GeoZoneEntity restricted = zone("r", "HYD", pickupSquare(), ZoneType.RESTRICTED, 0);
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(restricted));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));
        assertThat(r.isPickupAllowed()).isFalse();
        assertThat(r.getTotal().value()).isNotNull();

        GeoZoneEntity closed = zone("c", "HYD", pickupSquare(), ZoneType.MALL, 0);
        closed.setPickupAllowed(false);
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(closed));
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).isPickupAllowed()).isFalse();
    }

    @Test
    void zonesOfAnotherCityAreNotUsed() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(zone("x", "BLR", pickupSquare(), ZoneType.MALL, 0)));

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getPickupZoneId()).isNull();
    }

    @Test
    void zoneLookupFailurePricesWithoutZones() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        when(zoneRepo.findActiveForTenant("org-a")).thenThrow(new IllegalStateException("db down"));

        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(r.getPickupZoneId()).isNull();
        assertThat(r.getTotal().value()).isNotNull();
    }

    @Test
    void zonesAreReadOnlyForTheCallersOrganization() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        callerIs("SERVICE", "org-b");

        service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        verify(zoneRepo).findActiveForTenant("org-b");
        verify(zoneRepo, never()).findActiveForTenant("org-a");
    }

    // ── night window per city ────────────────────────────────────────────────

    @Test
    void nightChargeFollowsTheCitysTimeZone() {
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 10.0));
        build(Clock.fixed(EVENING_UTC, ZoneOffset.UTC));

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getNightChargeAmount().value()).isEqualByComparingTo("8.00");

        ServiceArea utcCity = hyderabad("UTC", "LIVE", "org-a");
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(utcCity));
        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getNightChargeAmount().value()).isEqualByComparingTo("0");
    }

    @Test
    void cityNightWindowSettingIsReadForThatCity() {
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 10.0));
        values.put(PricingSettingKeys.NIGHT_START + "|HYD", "23:00");
        build(Clock.fixed(EVENING_UTC, ZoneOffset.UTC)); // 22:30 IST: before this city's 23:00 start

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getNightChargeAmount().value()).isEqualByComparingTo("0");
    }

    @Test
    void malformedNightSettingOrTimeZoneFallsBackSafely() {
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 10.0));
        values.put(PricingSettingKeys.NIGHT_START, "late");
        build(Clock.fixed(EVENING_UTC, ZoneOffset.UTC));
        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getNightChargeAmount().value()).isEqualByComparingTo("8.00");

        when(locator.locate(anyDouble(), anyDouble(), any()))
                .thenReturn(CityLookup.found(hyderabad("Not/AZone", "LIVE", "org-a")));
        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getNightChargeAmount().value()).isNotNull();
    }

    // ── outside-area fee ─────────────────────────────────────────────────────

    @Test
    void dropOutsideTheCityIsChargedPerKmOnlyWithAllowWithFee() {
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));
        values.put(PricingSettingKeys.OUTSIDE_AREA_PER_KM_FEE, new BigDecimal("10"));

        FareEstimateResponse allow = service.estimate(trip(FAR_LAT, FAR_LNG));
        assertThat(allow.getDropInsideArea()).isFalse();
        assertThat(allow.getOutsideAreaKm()).isBetween(25.0, 27.0);
        assertThat(allow.getOutsideAreaFee().value()).isEqualByComparingTo("0");
        assertThat(allow.getTotal().value()).isEqualByComparingTo("80.00");

        values.put(PricingSettingKeys.DROP_OUTSIDE_AREA + "|HYD", "ALLOW_WITH_FEE");
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        FareEstimateResponse fee = service.estimate(trip(FAR_LAT, FAR_LNG));
        BigDecimal expected = BigDecimal.valueOf(fee.getOutsideAreaKm()).multiply(BigDecimal.TEN);
        assertThat(fee.getOutsideAreaFee().value().doubleValue()).isCloseTo(expected.doubleValue(), org.assertj.core.data.Offset.offset(0.05));
        assertThat(fee.getTotal().value()).isEqualByComparingTo(new BigDecimal("80.00").add(fee.getOutsideAreaFee().value()));
    }

    @Test
    void outsideAreaFeeIsNotSurged() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        values.put(PricingSettingKeys.DROP_OUTSIDE_AREA, "ALLOW_WITH_FEE");
        values.put(PricingSettingKeys.OUTSIDE_AREA_PER_KM_FEE, new BigDecimal("1"));
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));
        GeoZoneEntity pickup = zone("p", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        pickup.setSurgeMultiplier(new BigDecimal("2.00"));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(pickup));

        FareEstimateResponse r = service.estimate(trip(FAR_LAT, FAR_LNG));

        assertThat(r.getTotal().value()).isEqualByComparingTo(new BigDecimal("160.00").add(r.getOutsideAreaFee().value()));
    }

    // ── long pickup cap shown on the estimate ────────────────────────────────

    @Test
    void longPickupCapIsShownOnlyWhenTheFeeIsOnAndCapped() {
        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getLongPickupFeeMax()).isNull();

        values.put(PricingSettingKeys.LONG_PICKUP_FREE_KM + "|HYD", new BigDecimal("3"));
        values.put(PricingSettingKeys.LONG_PICKUP_PER_KM_FEE + "|HYD", new BigDecimal("5"));
        values.put(PricingSettingKeys.LONG_PICKUP_MAX_FEE + "|HYD", new BigDecimal("40"));
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));

        assertThat(service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG)).getLongPickupFeeMax().value()).isEqualByComparingTo("40.00");
    }

    // ── quote covers city and fees ───────────────────────────────────────────

    @Test
    void quoteVerifyReturnsTheSameTotalCityAndFees() {
        values.put(PricingSettingKeys.ZONES_ENABLED, true);
        build(Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC));
        defaultCard("org-a", card("def", "org-a", null, "20", "10", "1", "30", 0));
        when(zoneRepo.findActiveForTenant("org-a")).thenReturn(List.of(pickupZone(), airportZone()));
        PricingEstimateService estimates = new PricingEstimateService(service, quotes, mock(PromoCodeService.class),
                new MoneyProperties());

        FareEstimateResponse r = estimates.estimateWithPromo(trip(AIRPORT_LAT, AIRPORT_LNG));
        QuoteVerifyResponse verified = estimates.verifyQuote(
                new QuoteVerifyRequest(r.getQuoteToken(), "BIKE", PICKUP_LAT, PICKUP_LNG, "hyd"));

        assertThat(verified.valid()).isTrue();
        assertThat(verified.fareAmount()).isEqualTo(r.getTotal());
        assertThat(verified.cityCode()).isEqualTo("HYD");
        assertThat(verified.zonePickupFee()).isEqualTo(Money.of(new BigDecimal("50"), "INR"));
        assertThat(verified.zoneDropFee().value()).isEqualByComparingTo("70.00");
        assertThat(verified.outsideAreaFee().value()).isEqualByComparingTo("0");
    }

    @Test
    void quoteForOneCityIsRefusedForAnother() {
        FareEstimateResponse r = service.estimate(trip(AIRPORT_LAT, AIRPORT_LNG));

        assertThat(quotes.verify(r.getQuoteToken(), "BIKE", PICKUP_LAT, PICKUP_LNG, "BLR")).isEmpty();
    }

    // ── without live config ──────────────────────────────────────────────────

    @Test
    void withoutACityLocatorTheRequestCityStillSelectsTheCard() {
        FareConfigCacheProperties cacheProps = new FareConfigCacheProperties();
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T06:00:00Z"), ZoneOffset.UTC);
        PricingSettings plain = new PricingSettings(new FareQuoteProperties());
        FareCalculationService noLive = new FareCalculationService(cards, new SurgeService(), quotes,
                new FareConfigCache(cacheProps, clock), new CityResolver((CityLocator) null),
                new GeoZoneCatalog(zoneRepo, cacheProps, clock), plain, new LongPickupFeeService(plain, new MoneyProperties()), clock,
                new MoneyProperties());
        cityCard("org-a", "HYD", card("hyd", "org-a", "HYD", "21", "10", "1", "30", 0));
        FareEstimateRequest req = trip(AIRPORT_LAT, AIRPORT_LNG);
        req.setCityCode("HYD");

        FareEstimateResponse r = noLive.estimate(req);

        assertThat(r.getBaseFare().value()).isEqualByComparingTo("21.00");
        assertThat(r.getServiceable()).isNull();
        assertThat(r.getDropInsideArea()).isNull();
        assertThat(r.getPickupZoneId()).isNull();
    }
}
