package com.rider.rideservice.serviceability;


import com.rider.rideservice.shared.Money;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideServiceabilityServiceTest {

    /** Circle of 10 km around (17.4, 78.5); the pickup (17.41, 78.51) is inside, (18.5, 79.5) far outside. */
    private static final ServiceArea HYD_A = area("HYD", "LIVE", "org-a");
    private static final double IN_LAT = 17.41;
    private static final double IN_LNG = 78.51;
    private static final double OUT_LAT = 18.5;
    private static final double OUT_LNG = 79.5;

    private CityLocator locator;
    private RideSettings settings;
    private RideServiceabilityService service;

    private static ServiceArea area(String code, String status, String tenant) {
        return new ServiceArea(code, code, "METRO", "Asia/Kolkata", status, new GeoPoint(17.4, 78.5), 10.0,
                List.of(), tenant);
    }

    @BeforeEach
    void setUp() {
        locator = mock(CityLocator.class);
        settings = mock(RideSettings.class);
        when(settings.dropOutsideArea(any(), any())).thenReturn(DropOutsideAreaPolicy.ALLOW);
        service = new RideServiceabilityService(locator, settings);
    }

    private static RideNotServiceableException refusal(Runnable call) {
        try {
            call.run();
        } catch (RideNotServiceableException e) {
            return e;
        }
        throw new AssertionError("expected a refusal");
    }

    @Test
    void withoutALocator_everyBookingIsUnknownAndAllowed() {
        @SuppressWarnings("unchecked")
        ObjectProvider<CityLocator> none = mock(ObjectProvider.class);
        RideServiceabilityService off = new RideServiceabilityService(none,
                new RideSettings(new RideServiceProperties(null, null, null, null, null)));

        PickupCity city = off.checkBooking(IN_LAT, IN_LNG, OUT_LAT, OUT_LNG, "org-a");

        assertThat(city).isEqualTo(PickupCity.unknown());
        assertThat(city.enforced()).isFalse();
    }

    @Test
    void unknownLookup_neverRefuses_andDoesNotReadTheSwitch() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        when(settings.serviceabilityEnforced(any(), any())).thenReturn(true);

        PickupCity city = service.checkBooking(IN_LAT, IN_LNG, OUT_LAT, OUT_LNG, "org-a");

        assertThat(city.status()).isEqualTo(CityLookup.Status.UNKNOWN);
        assertThat(city.cityCode()).isNull();
        verify(settings, never()).serviceabilityEnforced(any(), any());
    }

    @Test
    void outside_withEnforceOn_isNotServiceable_readingTheOrganizationValue() {
        when(locator.locate(OUT_LAT, OUT_LNG, "org-a")).thenReturn(CityLookup.outside());
        when(settings.serviceabilityEnforced(null, "org-a")).thenReturn(true);

        RideNotServiceableException e = refusal(() -> service.checkBooking(OUT_LAT, OUT_LNG, IN_LAT, IN_LNG, "org-a"));

        assertThat(e.getErrorCode()).isEqualTo(ServiceabilityConstants.RIDE_NOT_SERVICEABLE);
        assertThat(e.getMessage()).isEqualTo(ServiceabilityConstants.MESSAGE_NOT_SERVICEABLE);
    }

    @Test
    void outside_withEnforceOff_isAllowedWithoutACity() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());

        PickupCity city = service.checkBooking(OUT_LAT, OUT_LNG, IN_LAT, IN_LNG, "org-a");

        assertThat(city).isEqualTo(new PickupCity(null, CityLookup.Status.OUTSIDE, false));
    }

    @Test
    void pausedCity_withEnforceOn_isNotServiceable() {
        when(locator.locate(anyDouble(), anyDouble(), any()))
                .thenReturn(CityLookup.found(area("HYD", "PAUSED", "org-a")));
        when(settings.serviceabilityEnforced("HYD", "org-a")).thenReturn(true);

        assertThat(refusal(() -> service.checkBooking(IN_LAT, IN_LNG, IN_LAT, IN_LNG, "org-a")).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_NOT_SERVICEABLE);
    }

    @Test
    void pausedCity_withEnforceOff_keepsItsCityCode() {
        when(locator.locate(anyDouble(), anyDouble(), any()))
                .thenReturn(CityLookup.found(area("HYD", "PAUSED", "org-a")));

        assertThat(service.checkBooking(IN_LAT, IN_LNG, IN_LAT, IN_LNG, "org-a").cityCode()).isEqualTo("HYD");
    }

    @Test
    void dropOutside_withBlock_isRefused() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(HYD_A));
        when(settings.serviceabilityEnforced("HYD", "org-a")).thenReturn(true);
        when(settings.dropOutsideArea("HYD", "org-a")).thenReturn(DropOutsideAreaPolicy.BLOCK);

        RideNotServiceableException e = refusal(() -> service.checkBooking(IN_LAT, IN_LNG, OUT_LAT, OUT_LNG, "org-a"));

        assertThat(e.getErrorCode()).isEqualTo(ServiceabilityConstants.RIDE_DROP_OUTSIDE_AREA);
        assertThat(e.getMessage()).isEqualTo(ServiceabilityConstants.MESSAGE_DROP_OUTSIDE_AREA);
    }

    @Test
    void dropInside_withBlock_isAllowed() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(HYD_A));
        when(settings.serviceabilityEnforced("HYD", "org-a")).thenReturn(true);
        when(settings.dropOutsideArea("HYD", "org-a")).thenReturn(DropOutsideAreaPolicy.BLOCK);

        PickupCity city = service.checkBooking(IN_LAT, IN_LNG, 17.42, 78.52, "org-a");

        assertThat(city).isEqualTo(new PickupCity("HYD", CityLookup.Status.FOUND, true));
    }

    @Test
    void dropOutside_withAllowWithFee_isAllowed() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(HYD_A));
        when(settings.serviceabilityEnforced("HYD", "org-a")).thenReturn(true);
        when(settings.dropOutsideArea("HYD", "org-a")).thenReturn(DropOutsideAreaPolicy.ALLOW_WITH_FEE);

        assertThatCode(() -> service.checkBooking(IN_LAT, IN_LNG, OUT_LAT, OUT_LNG, "org-a"))
                .doesNotThrowAnyException();
    }

    @Test
    void dropOutside_withBlockButEnforceOff_isAllowed() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(HYD_A));
        when(settings.dropOutsideArea("HYD", "org-a")).thenReturn(DropOutsideAreaPolicy.BLOCK);

        assertThat(service.checkBooking(IN_LAT, IN_LNG, OUT_LAT, OUT_LNG, "org-a").cityCode()).isEqualTo("HYD");
    }

    @Test
    void organizationA_cityIsNeverUsedForOrganizationB() {
        when(locator.locate(IN_LAT, IN_LNG, "org-a")).thenReturn(CityLookup.found(HYD_A));
        when(locator.locate(IN_LAT, IN_LNG, "org-b")).thenReturn(CityLookup.outside());
        when(settings.serviceabilityEnforced(null, "org-b")).thenReturn(true);

        assertThat(service.checkBooking(IN_LAT, IN_LNG, IN_LAT, IN_LNG, "org-a").cityCode()).isEqualTo("HYD");
        assertThat(refusal(() -> service.checkBooking(IN_LAT, IN_LNG, IN_LAT, IN_LNG, "org-b")).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_NOT_SERVICEABLE);
        verify(settings, never()).serviceabilityEnforced("HYD", "org-b");
    }

    private static PricingEstimateResponse estimate(Boolean pickupAllowed) {
        return new PricingEstimateResponse(null, null, null, Money.of(BigDecimal.TEN, "INR"), null, null, null, null, null,
                "HYD", true, pickupAllowed, true, "z1", "Airport", "AIRPORT", null, null, null,
                null, null, null, null, null, "HYD");
    }

    @Test
    void estimate_pickupNotAllowed_withEnforceOn_isRestricted() {
        PickupCity enforced = new PickupCity("HYD", CityLookup.Status.FOUND, true);

        assertThatThrownBy(() -> service.checkEstimate(enforced, estimate(false)))
                .isInstanceOf(RideNotServiceableException.class)
                .hasMessage(ServiceabilityConstants.MESSAGE_PICKUP_RESTRICTED)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_PICKUP_RESTRICTED);
    }

    @Test
    void estimate_allowedOrUnknownOrMissing_orEnforceOff_neverRefuses() {
        PickupCity enforced = new PickupCity("HYD", CityLookup.Status.FOUND, true);
        PickupCity notEnforced = new PickupCity("HYD", CityLookup.Status.FOUND, false);

        assertThatCode(() -> {
            service.checkEstimate(enforced, estimate(true));
            service.checkEstimate(enforced, estimate(null));
            service.checkEstimate(enforced, null);
            service.checkEstimate(notEnforced, estimate(false));
            service.checkEstimate(PickupCity.unknown(), estimate(false));
        }).doesNotThrowAnyException();
    }
}
