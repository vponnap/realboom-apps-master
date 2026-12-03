package com.rider.rideservice.serviceability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.operator.RideOperatorResolver;
import com.rider.rideservice.operator.SaleOperator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The booking check also decides the ride's operator, whether or not the location refusals are switched on. */
class RideServiceabilityOperatorTest {

    private static final ServiceArea VJW = new ServiceArea("VJW", "Vijayawada", "TIER_2", "Asia/Kolkata", "LIVE",
            new GeoPoint(16.5, 80.6), 10.0, List.of(), null, "loc-vjw");

    private CityLocator locator;
    private RideSettings settings;
    private RideOperatorResolver operators;
    private RideServiceabilityService service;

    @BeforeEach
    void setUp() {
        locator = mock(CityLocator.class);
        settings = mock(RideSettings.class);
        operators = mock(RideOperatorResolver.class);
        when(settings.dropOutsideArea(any(), any())).thenReturn(DropOutsideAreaPolicy.ALLOW);
        service = new RideServiceabilityService(locator, settings, operators);
    }

    @Test
    void theOperatorIsDecidedWhenRefusalsAreOff() {
        CityLookup lookup = CityLookup.found(VJW);
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(lookup);
        when(settings.serviceabilityEnforced("VJW", "org-a")).thenReturn(false);
        when(operators.resolve("org-a", lookup, 16.51, 80.61)).thenReturn(SaleOperator.franchise("f-1"));

        PickupCity city = service.checkBooking(16.51, 80.61, 16.52, 80.62, "org-a");

        assertThat(city.cityCode()).isEqualTo("VJW");
        assertThat(city.operator()).isEqualTo(SaleOperator.franchise("f-1"));
    }

    @Test
    void theOperatorIsDecidedOnceTheLocationChecksPassed() {
        CityLookup lookup = CityLookup.found(VJW);
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(lookup);
        when(settings.serviceabilityEnforced("VJW", "org-a")).thenReturn(true);
        when(operators.resolve("org-a", lookup, 16.51, 80.61)).thenReturn(SaleOperator.organization("org-a"));

        assertThat(service.checkBooking(16.51, 80.61, 16.52, 80.62, "org-a").operator()).isEqualTo(SaleOperator.organization("org-a"));
    }

    @Test
    void aLocationRefusalComesFirstAndNoOperatorIsLookedUp() {
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(CityLookup.outside());
        when(settings.serviceabilityEnforced(null, "org-a")).thenReturn(true);

        assertThatThrownBy(() -> service.checkBooking(18.5, 79.5, 18.6, 79.6, "org-a"))
                .isInstanceOf(RideNotServiceableException.class)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode()).isEqualTo(ServiceabilityConstants.RIDE_NOT_SERVICEABLE);
        verify(operators, never()).resolve(any(), any(), any(), any());
    }

    @Test
    void anAreaNoFranchiseServesRefusesTheBooking() {
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(CityLookup.found(VJW));
        when(operators.resolve(eq("org-a"), any(), any(), any())).thenThrow(new RideNotServiceableException(
                ServiceabilityConstants.RIDE_AREA_NOT_SERVED, ServiceabilityConstants.MESSAGE_AREA_NOT_SERVED));

        assertThatThrownBy(() -> service.checkBooking(16.51, 80.61, 16.52, 80.62, "org-a"))
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode()).isEqualTo(ServiceabilityConstants.RIDE_AREA_NOT_SERVED);
    }

    @Test
    void anUnknownCityStillAsksForTheOperatorWithTheUnknownLookup() {
        CityLookup unknown = CityLookup.unknown();
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(unknown);
        when(operators.resolve("org-a", unknown, 16.51, 80.61)).thenReturn(SaleOperator.organization("org-a"));

        PickupCity city = service.checkBooking(16.51, 80.61, 16.52, 80.62, "org-a");

        assertThat(city.status()).isEqualTo(CityLookup.Status.UNKNOWN);
        assertThat(city.operator()).isEqualTo(SaleOperator.organization("org-a"));
    }

    @Test
    void withoutALocatorTheOperatorIsAskedWithNoLookup() {
        RideServiceabilityService noLocator = new RideServiceabilityService(null, settings, operators);
        when(operators.resolve("org-a", null, 16.51, 80.61)).thenReturn(SaleOperator.organization("org-a"));

        assertThat(noLocator.checkBooking(16.51, 80.61, 16.52, 80.62, "org-a").operator()).isEqualTo(SaleOperator.organization("org-a"));
    }

    @Test
    void withoutAResolverNoOperatorIsDecided() {
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(CityLookup.found(VJW));

        assertThat(new RideServiceabilityService(locator, settings).checkBooking(16.51, 80.61, 16.52, 80.62, "org-a").operator()).isNull();
        assertThat(new PickupCity("VJW", CityLookup.Status.FOUND, false).operator()).isNull();
    }
}
