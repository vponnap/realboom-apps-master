package com.rider.pricingservice.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.ServiceArea;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.ZoneType;
import com.rider.pricingservice.repository.GeoZoneRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static com.rider.pricingservice.service.CityPricingFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** City resolution (request city, located city, UNKNOWN/OUTSIDE), zone matching rules and the zone cache. */
class CityResolverAndZoneMatchingTest {

    private final ServiceArea hyd = hyderabad("Asia/Kolkata", "LIVE", "org-a");

    // ── CityResolver ────────────────────────────────────────────────────────

    @Test
    void withoutALocatorOnlyTheRequestCityIsKnown() {
        @SuppressWarnings("unchecked")
        ObjectProvider<CityLocator> none = mock(ObjectProvider.class);
        CityResolver resolver = new CityResolver(none);

        assertThat(resolver.resolve(" hyd ", 1.0, 2.0, "org-a")).isEqualTo(new CityContext("HYD", null, null));
        assertThat(resolver.resolve(null, 1.0, 2.0, "org-a")).isEqualTo(CityContext.none());
    }

    @Test
    void locatedCityIsUsedWhenTheRequestHasNone() {
        CityLocator locator = mock(CityLocator.class);
        when(locator.locate(1.0, 2.0, "org-a")).thenReturn(CityLookup.found(hyd));

        CityContext c = new CityResolver(locator).resolve(null, 1.0, 2.0, "org-a");

        assertThat(c.cityCode()).isEqualTo("HYD");
        assertThat(c.area()).isSameAs(hyd);
        assertThat(c.serviceable()).isTrue();
        assertThat(c.hasArea()).isTrue();
    }

    @Test
    void unknownNeverRefusesAndOutsideIsNotServiceable() {
        CityLocator locator = mock(CityLocator.class);
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        CityResolver resolver = new CityResolver(locator);
        assertThat(resolver.resolve(null, 1.0, 2.0, "org-a").serviceable()).isNull();
        assertThat(resolver.resolve(null, null, null, "org-a")).isEqualTo(CityContext.none());
        verify(locator, times(1)).locate(anyDouble(), anyDouble(), any());

        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());
        CityContext outside = resolver.resolve(null, 1.0, 2.0, "org-a");
        assertThat(outside.serviceable()).isFalse();
        assertThat(outside.cityCode()).isNull();
    }

    @Test
    void requestedCityTakesItsAreaByCodeWhenThePickupIsElsewhere() {
        CityLocator locator = mock(CityLocator.class);
        ServiceArea blr = new ServiceArea("BLR", "Bengaluru", "METRO", "Asia/Kolkata", "LIVE", HYD_CENTER, 5.0, List.of(), null);
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(hyd));
        when(locator.byCode(eq("BLR"), eq("org-a"))).thenReturn(Optional.of(blr));
        CityResolver resolver = new CityResolver(locator);

        CityContext c = resolver.resolve("blr", 1.0, 2.0, "org-a");
        assertThat(c.cityCode()).isEqualTo("BLR");
        assertThat(c.area()).isSameAs(blr);
        assertThat(c.serviceable()).isTrue();

        CityContext same = resolver.resolve("HYD", 1.0, 2.0, "org-a");
        assertThat(same.area()).isSameAs(hyd);
        verify(locator, never()).byCode(eq("HYD"), any());

        when(locator.byCode(eq("XYZ"), any())).thenReturn(Optional.empty());
        assertThat(resolver.resolve("XYZ", null, null, "org-a").area()).isNull();
    }

    @Test
    void normalizeUpperCasesAndBlanksToNull() {
        assertThat(CityResolver.normalize(" hyd ")).isEqualTo("HYD");
        assertThat(CityResolver.normalize(" ")).isNull();
        assertThat(CityResolver.normalize(null)).isNull();
    }

    // ── GeoZoneMatcher ──────────────────────────────────────────────────────

    @Test
    void matchHonoursPointVehicleAndPriorityWithAStableTieBreak() {
        GeoZoneEntity a = zone("a", "HYD", pickupSquare(), ZoneType.OTHER, 2);
        GeoZoneEntity b = zone("b", "HYD", pickupSquare(), ZoneType.OTHER, 2);
        GeoZoneEntity autoOnly = zone("c", "HYD", pickupSquare(), ZoneType.OTHER, 9);
        autoOnly.setVehicleTypes(new ArrayList<>(List.of("AUTO")));

        assertThat(GeoZoneMatcher.match(List.of(b, a, autoOnly), PICKUP_LAT, PICKUP_LNG, "BIKE")).containsSame(a);
        assertThat(GeoZoneMatcher.match(List.of(b, a, autoOnly), PICKUP_LAT, PICKUP_LNG, "AUTO")).containsSame(autoOnly);
        assertThat(GeoZoneMatcher.match(List.of(a), FAR_LAT, FAR_LNG, "BIKE")).isEmpty();
        assertThat(GeoZoneMatcher.match(List.of(a), null, PICKUP_LNG, "BIKE")).isEmpty();
        assertThat(GeoZoneMatcher.match(null, PICKUP_LAT, PICKUP_LNG, "BIKE")).isEmpty();
    }

    @Test
    void degeneratePolygonsContainNothing() {
        GeoZoneEntity tiny = zone("t", "HYD", new ArrayList<>(List.of(new double[]{1, 1}, new double[]{2, 2})), ZoneType.OTHER, 0);
        List<double[]> broken = new ArrayList<>(List.of(new double[]{17.39}, new double[]{17.39, 78.49}, new double[]{17.41, 78.49}));
        GeoZoneEntity bad = zone("x", "HYD", broken, ZoneType.OTHER, 0);
        GeoZoneEntity nil = zone("n", "HYD", null, ZoneType.OTHER, 0);

        assertThat(GeoZoneMatcher.match(List.of(tiny, bad, nil), PICKUP_LAT, PICKUP_LNG, "BIKE")).isEmpty();
    }

    @Test
    void forCityKeepsTheCitysZonesAndCitylessOnes() {
        GeoZoneEntity hydZone = zone("h", " hyd ", pickupSquare(), ZoneType.OTHER, 0);
        GeoZoneEntity blank = zone("blank", " ", pickupSquare(), ZoneType.OTHER, 0);
        GeoZoneEntity blr = zone("b", "BLR", pickupSquare(), ZoneType.OTHER, 0);

        assertThat(GeoZoneMatcher.forCity(List.of(hydZone, blank, blr), "HYD")).containsExactly(hydZone, blank);
        assertThat(GeoZoneMatcher.forCity(List.of(hydZone, blank, blr), null)).hasSize(3);
        assertThat(GeoZoneMatcher.forCity(null, "HYD")).isEmpty();
    }

    @Test
    void zoneEntityRules() {
        GeoZoneEntity z = zone("z", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        assertThat(z.appliesTo(null)).isTrue();
        z.setVehicleTypes(null);
        assertThat(z.appliesTo("BIKE")).isTrue();
        z.setVehicleTypes(new ArrayList<>(List.of("bike")));
        assertThat(z.appliesTo("BIKE")).isTrue();
        assertThat(z.appliesTo(null)).isFalse();
        assertThat(z.allowsPickup()).isTrue();
        assertThat(z.hasActiveSurge(Instant.EPOCH)).isFalse();
    }

    // ── GeoZoneCatalog ──────────────────────────────────────────────────────

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now = new AtomicReference<>(Instant.EPOCH);

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
        void advance(Duration d) { now.set(now.get().plus(d)); }
    }

    @Test
    void catalogCachesPerOrganizationExpiresAndInvalidates() {
        GeoZoneRepository repo = mock(GeoZoneRepository.class);
        when(repo.findActiveForTenant("org-a")).thenReturn(List.of(zone("a", "HYD", pickupSquare(), ZoneType.OTHER, 0)));
        when(repo.findActiveForTenant(null)).thenReturn(List.of());
        FareConfigCacheProperties props = new FareConfigCacheProperties();
        props.setTtl(Duration.ofSeconds(30));
        MutableClock clock = new MutableClock();
        GeoZoneCatalog catalog = new GeoZoneCatalog(repo, props, clock);

        assertThat(catalog.activeZones("org-a", "HYD")).hasSize(1);
        assertThat(catalog.activeZones("org-a", "BLR")).isEmpty();
        assertThat(catalog.activeZones(null)).isEmpty();
        verify(repo, times(1)).findActiveForTenant("org-a");
        assertThat(catalog.size()).isEqualTo(2);

        clock.advance(Duration.ofSeconds(31));
        catalog.activeZones("org-a");
        verify(repo, times(2)).findActiveForTenant("org-a");

        catalog.invalidateAfterCommit();
        assertThat(catalog.size()).isZero();
    }

    @Test
    void catalogWithCacheOffAlwaysReadsAndClearsWhenFull() {
        GeoZoneRepository repo = mock(GeoZoneRepository.class);
        when(repo.findActiveForTenant(any())).thenReturn(List.of());
        FareConfigCacheProperties off = new FareConfigCacheProperties();
        off.setEnabled(false);
        GeoZoneCatalog uncached = new GeoZoneCatalog(repo, off, Clock.systemUTC());
        uncached.activeZones("org-a");
        uncached.activeZones("org-a");
        verify(repo, times(2)).findActiveForTenant("org-a");

        FareConfigCacheProperties small = new FareConfigCacheProperties();
        small.setMaxEntries(1);
        GeoZoneCatalog tiny = new GeoZoneCatalog(repo, small, Clock.systemUTC());
        tiny.activeZones("org-a");
        tiny.activeZones("org-b");
        assertThat(tiny.size()).isEqualTo(1);
    }

    @Test
    void catalogInvalidatesAgainAfterCommit() {
        GeoZoneRepository repo = mock(GeoZoneRepository.class);
        when(repo.findActiveForTenant(any())).thenReturn(List.of());
        GeoZoneCatalog catalog = new GeoZoneCatalog(repo, new FareConfigCacheProperties(), Clock.systemUTC());
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            catalog.invalidateAfterCommit();
            catalog.activeZones("org-a");
            assertThat(catalog.size()).isEqualTo(1);
            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                    .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            assertThat(catalog.size()).isZero();
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
