package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.ZoneType;
import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.dto.ZoneSurgeOverrideRequest;
import com.rider.pricingservice.dto.ZoneSurgeOverrideResponse;
import com.rider.pricingservice.exception.ForbiddenException;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.GeoZoneRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.rider.pricingservice.service.CityPricingFixture.callerIs;
import static com.rider.pricingservice.service.CityPricingFixture.noCaller;
import static com.rider.pricingservice.service.CityPricingFixture.pickupSquare;
import static com.rider.pricingservice.service.CityPricingFixture.zone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Geo-zone service-area fields, the internal zone list, and the manual zone surge (validation, tenancy, expiry). */
class GeoZoneAreaAndSurgeTest {

    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");

    private GeoZoneRepository repository;
    private GeoZoneCatalog catalog;
    private GeoZoneService service;
    /** The Config catalogue the check asks; null (no catalogue, so nothing is checked) until a test sets one. */
    private com.railcab.configclient.vehicle.VehicleTypeCatalogue catalogue;
    private final VehicleTypeCheck vehicleTypeCheck = new VehicleTypeCheck(() -> catalogue);

    @BeforeEach
    void setUp() {
        repository = mock(GeoZoneRepository.class);
        catalog = mock(GeoZoneCatalog.class);
        service = new GeoZoneService(repository, catalog, Clock.fixed(NOW, ZoneOffset.UTC), vehicleTypeCheck, new MoneyProperties());
        when(repository.save(any(GeoZoneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        callerIs("ADMIN", "org-a");
    }

    @AfterEach
    void tearDown() {
        noCaller();
    }

    private static GeoZoneRequest request() {
        GeoZoneRequest r = new GeoZoneRequest();
        r.setName(" Airport ");
        r.setCity("HYD");
        r.setPolygonCoordinates(pickupSquare());
        return r;
    }

    private GeoZoneEntity owned(String id, String tenant) {
        GeoZoneEntity z = zone(id, "HYD", pickupSquare(), ZoneType.OTHER, 0);
        z.setTenantId(tenant);
        when(repository.findById(id)).thenReturn(Optional.of(z));
        return z;
    }

    // ── service-area fields ─────────────────────────────────────────────────

    @Test
    void createTakesTheDefaultsWhenTheNewFieldsAreMissing() {
        GeoZoneResponse r = service.create(request());

        assertThat(r.zoneType()).isEqualTo("OTHER");
        assertThat(r.pickupFee().value()).isEqualByComparingTo("0");
        assertThat(r.dropFee().value()).isEqualByComparingTo("0");
        assertThat(r.vehicleTypes()).isEmpty();
        assertThat(r.pickupAllowed()).isTrue();
        assertThat(r.priority()).isZero();
        assertThat(r.queueEnabled()).isFalse();
        assertThat(r.surgeMultiplier()).isNull();
        assertThat(r.createdAt()).isEqualTo(NOW);
        verify(catalog).invalidateAfterCommit();
    }

    @Test
    void createStoresEveryNewFieldNormalized() {
        GeoZoneRequest req = request();
        req.setZoneType("airport");
        req.setPickupFee(Money.of(new BigDecimal("49.999"), "INR"));
        req.setDropFee(Money.of(new BigDecimal("70"), "INR"));
        req.setVehicleTypes(List.of("bike,Cab Economy", "BIKE"));
        req.setPickupAllowed(false);
        req.setPriority(7);
        req.setQueueEnabled(true);

        GeoZoneResponse r = service.create(req);

        assertThat(r.zoneType()).isEqualTo("AIRPORT");
        assertThat(r.pickupFee()).isEqualTo(Money.of(new BigDecimal("50.00"), "INR"));
        assertThat(r.dropFee().value()).isEqualByComparingTo("70.00");
        assertThat(r.vehicleTypes()).containsExactly("BIKE", "CAB_ECONOMY");
        assertThat(r.pickupAllowed()).isFalse();
        assertThat(r.priority()).isEqualTo(7);
        assertThat(r.queueEnabled()).isTrue();
    }

    @Test
    void updateKeepsFieldsTheRequestLeavesOut() {
        GeoZoneEntity z = owned("z1", "org-a");
        z.setZoneType(ZoneType.MALL);
        z.setPickupFee(new BigDecimal("10.00"));
        z.setVehicleTypes(new ArrayList<>(List.of("AUTO")));
        z.setPriority(3);

        GeoZoneResponse r = service.update("z1", request());

        assertThat(r.zoneType()).isEqualTo("MALL");
        assertThat(r.pickupFee().value()).isEqualByComparingTo("10.00");
        assertThat(r.vehicleTypes()).containsExactly("AUTO");
        assertThat(r.priority()).isEqualTo(3);

        GeoZoneRequest clear = request();
        clear.setVehicleTypes(List.of());
        assertThat(service.update("z1", clear).vehicleTypes()).isEmpty();
    }

    @Test
    void invalidNewFieldsAreRejected() {
        GeoZoneRequest type = request();
        type.setZoneType("CASINO");
        assertThatThrownBy(() -> service.create(type)).isInstanceOf(PricingException.class).hasMessageContaining("zoneType");

        GeoZoneRequest fee = request();
        fee.setPickupFee(new Money("INR", new BigDecimal("-1")));
        assertThatThrownBy(() -> service.create(fee)).isInstanceOf(PricingException.class).hasMessageContaining("pickupFee");

        GeoZoneRequest bigFee = request();
        bigFee.setDropFee(Money.of(new BigDecimal("10000.01"), "INR"));
        assertThatThrownBy(() -> service.create(bigFee)).isInstanceOf(PricingException.class).hasMessageContaining("dropFee");

        GeoZoneRequest priority = request();
        priority.setPriority(1001);
        assertThatThrownBy(() -> service.create(priority)).isInstanceOf(PricingException.class).hasMessageContaining("priority");
        priority.setPriority(-1);
        assertThatThrownBy(() -> service.create(priority)).isInstanceOf(PricingException.class).hasMessageContaining("priority");

        GeoZoneRequest vehicles = request();
        vehicles.setVehicleTypes(List.of("not a code!"));
        assertThatThrownBy(() -> service.create(vehicles)).isInstanceOf(PricingException.class).hasMessageContaining("vehicleTypes");

        GeoZoneRequest nullEntry = request();
        List<String> withNull = new ArrayList<>();
        withNull.add(null);
        withNull.add("AUTO");
        nullEntry.setVehicleTypes(withNull);
        assertThat(service.create(nullEntry).vehicleTypes()).containsExactly("AUTO");
        verify(repository, org.mockito.Mockito.times(1)).save(any());
    }

    @Test
    void aZoneFilterNamingATypeTheConfigCatalogueDoesNotKnowIsRejected() {
        catalogue = org.mockito.Mockito.mock(com.railcab.configclient.vehicle.VehicleTypeCatalogue.class);
        when(catalogue.codes(any())).thenReturn(java.util.Optional.of(java.util.Set.of("AUTO", "SUV_XL")));
        GeoZoneRequest unknown = request();
        unknown.setVehicleTypes(List.of("auto", "van b"));
        assertThatThrownBy(() -> service.create(unknown)).isInstanceOf(PricingException.class)
                .hasMessage("vehicleTypes: Unknown vehicle type: VAN_B");
        verify(repository, org.mockito.Mockito.never()).save(any());
        GeoZoneRequest known = request();
        known.setVehicleTypes(List.of("Suv Xl"));
        assertThat(service.create(known).vehicleTypes()).containsExactly("SUV_XL");
    }

    @Test
    void aZoneFilterIsAcceptedWhileTheCatalogueCannotAnswer() {
        catalogue = org.mockito.Mockito.mock(com.railcab.configclient.vehicle.VehicleTypeCatalogue.class);
        when(catalogue.codes(any())).thenReturn(java.util.Optional.empty());
        GeoZoneRequest zone = request();
        zone.setVehicleTypes(List.of("suv_xl"));
        assertThat(service.create(zone).vehicleTypes()).containsExactly("SUV_XL");
    }

    @Test
    void deleteClearsTheZoneCache() {
        owned("z1", "org-a");

        service.delete("z1");

        verify(catalog).invalidateAfterCommit();
    }

    // ── internal zone list ──────────────────────────────────────────────────

    @Test
    void activeListIsTheCallersOrganizationFilteredByCity() {
        GeoZoneEntity hyd = zone("h", "HYD", pickupSquare(), ZoneType.AIRPORT, 0);
        GeoZoneEntity blr = zone("b", "BLR", pickupSquare(), ZoneType.AIRPORT, 0);
        GeoZoneEntity any = zone("n", null, pickupSquare(), ZoneType.OTHER, 0);
        when(repository.findActiveForTenant("org-a")).thenReturn(List.of(hyd, blr, any));

        assertThat(service.listActive("hyd")).extracting(GeoZoneResponse::id).containsExactly("h", "n");
        assertThat(service.listActive(null)).extracting(GeoZoneResponse::id).containsExactly("h", "b", "n");
        verify(repository, never()).findActiveForTenant("org-b");
    }

    // ── manual zone surge ───────────────────────────────────────────────────

    @Test
    void setSurgeStoresItRoundedAndClearsTheCache() {
        owned("z1", "org-a");

        ZoneSurgeOverrideResponse r = service.setSurgeOverride("z1",
                new ZoneSurgeOverrideRequest(new BigDecimal("1.755"), NOW.plusSeconds(3600), " admin-1 "));

        assertThat(r.zoneId()).isEqualTo("z1");
        assertThat(r.multiplier()).isEqualByComparingTo("1.76");
        assertThat(r.expiresAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(r.setBy()).isEqualTo("admin-1");
        assertThat(r.active()).isTrue();
        assertThat(r.cityCode()).isEqualTo("HYD");
        verify(catalog).invalidateAfterCommit();
    }

    @Test
    void setSurgeWithoutExpiryOrSetterIsAllowed() {
        owned("z1", "org-a");

        ZoneSurgeOverrideResponse r = service.setSurgeOverride("z1", new ZoneSurgeOverrideRequest(BigDecimal.TEN, null, " "));

        assertThat(r.active()).isTrue();
        assertThat(r.setBy()).isNull();
    }

    @Test
    void invalidSurgeIsRejected() {
        owned("z1", "org-a");

        assertThatThrownBy(() -> service.setSurgeOverride("z1", new ZoneSurgeOverrideRequest(new BigDecimal("0.9"), null, null)))
                .isInstanceOf(PricingException.class).hasMessageContaining("multiplier");
        assertThatThrownBy(() -> service.setSurgeOverride("z1", new ZoneSurgeOverrideRequest(new BigDecimal("10.01"), null, null)))
                .isInstanceOf(PricingException.class).hasMessageContaining("multiplier");
        assertThatThrownBy(() -> service.setSurgeOverride("z1", new ZoneSurgeOverrideRequest(null, null, null)))
                .isInstanceOf(PricingException.class);
        assertThatThrownBy(() -> service.setSurgeOverride("z1", null)).isInstanceOf(PricingException.class);
        assertThatThrownBy(() -> service.setSurgeOverride("z1", new ZoneSurgeOverrideRequest(BigDecimal.ONE, NOW, null)))
                .isInstanceOf(PricingException.class).hasMessageContaining("expiresAt");
        assertThatThrownBy(() -> service.setSurgeOverride("z1", new ZoneSurgeOverrideRequest(BigDecimal.ONE, null, "x".repeat(65))))
                .isInstanceOf(PricingException.class).hasMessageContaining("setBy");
    }

    @Test
    void clearSurgeRemovesIt() {
        GeoZoneEntity z = owned("z1", "org-a");
        z.setSurgeMultiplier(new BigDecimal("2.00"));
        z.setSurgeSetBy("a");

        ZoneSurgeOverrideResponse r = service.clearSurgeOverride("z1");

        assertThat(r.multiplier()).isNull();
        assertThat(r.active()).isFalse();
        assertThat(z.getSurgeSetBy()).isNull();
        verify(catalog).invalidateAfterCommit();
    }

    @Test
    void surgeListShowsOnlyUnexpiredSurgesOfTheCallersScope() {
        GeoZoneEntity live = zone("live", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        live.setSurgeMultiplier(new BigDecimal("1.50"));
        live.setSurgeExpiresAt(NOW.plusSeconds(60));
        GeoZoneEntity forever = zone("forever", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        forever.setSurgeMultiplier(new BigDecimal("1.20"));
        GeoZoneEntity expired = zone("old", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        expired.setSurgeMultiplier(new BigDecimal("3.00"));
        expired.setSurgeExpiresAt(NOW.minusSeconds(1));
        GeoZoneEntity none = zone("none", "HYD", pickupSquare(), ZoneType.OTHER, 0);
        when(repository.findActiveForTenant("org-a")).thenReturn(List.of(live, forever, expired, none));

        assertThat(service.listSurgeOverrides()).extracting(ZoneSurgeOverrideResponse::zoneId)
                .containsExactly("live", "forever");
    }

    @Test
    void anotherOrganizationsZoneLooksAbsentAndASharedZoneCannotBeChanged() {
        owned("b", "org-b");
        owned("s", null);

        assertThatThrownBy(() -> service.setSurgeOverride("b", new ZoneSurgeOverrideRequest(BigDecimal.ONE, null, null)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.clearSurgeOverride("b")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.setSurgeOverride("s", new ZoneSurgeOverrideRequest(BigDecimal.ONE, null, null)))
                .isInstanceOf(ForbiddenException.class);
        verify(repository, never()).save(any());
    }
}
