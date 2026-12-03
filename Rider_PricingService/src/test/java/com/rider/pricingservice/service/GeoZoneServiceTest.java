package com.rider.pricingservice.service;


import com.rider.pricingservice.shared.money.Money;
import com.rider.pricingservice.config.MoneyProperties;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.dto.GeoZoneRequest;
import com.rider.pricingservice.dto.GeoZoneResponse;
import com.rider.pricingservice.exception.NotFoundException;
import com.rider.pricingservice.exception.PricingException;
import com.rider.pricingservice.repository.GeoZoneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GeoZoneServiceTest {

    private GeoZoneRepository repository;
    private GeoZoneService service;

    @BeforeEach
    void setUp() {
        repository = mock(GeoZoneRepository.class);
        service = new GeoZoneService(repository, new GeoZoneCatalog(repository, new FareConfigCacheProperties(), java.time.Clock.systemUTC()), java.time.Clock.systemUTC(), VehicleTypeCheck.notChecked(), new MoneyProperties());
        when(repository.save(any(GeoZoneEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static GeoZoneRequest request(String name, List<double[]> polygon) {
        GeoZoneRequest r = new GeoZoneRequest();
        r.setName(name);
        r.setPolygonCoordinates(polygon);
        r.setBaseFareOverride(Money.of(new java.math.BigDecimal("15.0"), "INR"));
        r.setPerKmOverride(new java.math.BigDecimal("25.0"));
        return r;
    }

    private static List<double[]> triangle() {
        return List.of(new double[]{17.38, 78.48}, new double[]{17.40, 78.50}, new double[]{17.37, 78.52});
    }

    @Test
    void create_storesTheZoneWithAGeneratedIdAndOverrides() {
        GeoZoneResponse zone = service.create(request("  ridezone-1 ", triangle()));

        assertThat(zone.id()).isNotBlank();
        assertThat(zone.name()).isEqualTo("ridezone-1");
        assertThat(zone.baseFareOverride()).isEqualTo(Money.of(new java.math.BigDecimal("15"), "INR"));
        assertThat(zone.perKmOverride()).isEqualByComparingTo("25.0");
        assertThat(zone.active()).isTrue();
        assertThat(zone.createdAt()).isNotNull();
        assertThat(zone.polygonCoordinates()).hasSize(3);
        ArgumentCaptor<GeoZoneEntity> saved = ArgumentCaptor.forClass(GeoZoneEntity.class);
        verify(repository).save(saved.capture());
        GeoZoneEntity entity = saved.getValue();
        assertThat(List.of(entity.getBaseFareOverrideCurrency(), entity.getPerKmOverrideCurrency(),
                entity.getPickupFeeCurrency(), entity.getDropFeeCurrency())).containsOnly("INR");
    }

    @Test
    void create_rejectsAPolygonWithFewerThanThreePoints() {
        List<double[]> line = List.of(new double[]{17.38, 78.48}, new double[]{17.40, 78.50});

        assertThatThrownBy(() -> service.create(request("z", line))).isInstanceOf(PricingException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsOutOfRangeCoordinatesAndBlankNames() {
        List<double[]> bad = List.of(new double[]{91, 78}, new double[]{17.4, 78.5}, new double[]{17.3, 78.6});

        assertThatThrownBy(() -> service.create(request("z", bad))).isInstanceOf(PricingException.class);
        assertThatThrownBy(() -> service.create(request("  ", triangle()))).isInstanceOf(PricingException.class);
    }

    @Test
    void update_keepsThePerKmOverrideNullWhenNoneIsGiven() {
        GeoZoneEntity existing = new GeoZoneEntity();
        existing.setId("z-1");
        existing.setName("old");
        existing.setPerKmOverride(new java.math.BigDecimal("30.0"));
        when(repository.findById("z-1")).thenReturn(Optional.of(existing));
        GeoZoneRequest r = request("new", triangle());
        r.setPerKmOverride(null);

        GeoZoneResponse zone = service.update("z-1", r);

        assertThat(zone.name()).isEqualTo("new");
        assertThat(zone.perKmOverride()).isNull();
        assertThat(existing.getPerKmOverrideCurrency()).as("no amount, no currency").isNull();
    }

    @Test
    void update_keepsTheCurrencyTheZoneIsAlreadyStoredIn() {
        GeoZoneEntity existing = new GeoZoneEntity();
        existing.setId("z-2");
        existing.setName("old");
        existing.setBaseFareOverrideCurrency("USD");
        when(repository.findById("z-2")).thenReturn(Optional.of(existing));

        service.update("z-2", request("new", triangle()));

        assertThat(existing.getBaseFareOverrideCurrency()).isEqualTo("USD");
        assertThat(existing.getPerKmOverrideCurrency()).isEqualTo("USD");
        assertThat(existing.getPickupFeeCurrency()).isEqualTo("USD");
        assertThat(existing.getDropFeeCurrency()).isEqualTo("USD");
    }

    @Test
    void getAndDelete_ofAnUnknownZone_areNotFound() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("missing")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.delete("missing")).isInstanceOf(NotFoundException.class);
    }
}
