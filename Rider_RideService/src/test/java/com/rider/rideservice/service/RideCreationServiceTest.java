package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.client.dto.RouteResponse;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.CreateRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.serviceability.DropOutsideAreaPolicy;
import com.rider.rideservice.serviceability.RideNotServiceableException;
import com.rider.rideservice.serviceability.RideServiceabilityService;
import com.rider.rideservice.serviceability.ServiceabilityConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideCreationServiceTest {

    /** Hyderabad-like circle of 20 km around (17.4, 78.5). */
    private static final ServiceArea HYD = new ServiceArea("HYD", "Hyderabad", "METRO", "Asia/Kolkata", "LIVE",
            new GeoPoint(17.4, 78.5), 20.0, List.of(), null);

    private RideService rideService;
    private LocationServiceClient location;
    private PricingServiceClient pricing;
    private CityLocator cityLocator;
    private RideSettings settings;
    private RideCreationService service;
    private CreateRideRequest req;

    @BeforeEach
    void setUp() {
        rideService = mock(RideService.class);
        location = mock(LocationServiceClient.class);
        pricing = mock(PricingServiceClient.class);
        cityLocator = mock(CityLocator.class);
        settings = mock(RideSettings.class);
        when(settings.dropOutsideArea(any(), any())).thenReturn(DropOutsideAreaPolicy.ALLOW);
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        service = new RideCreationService(rideService, new RideFareQuoter(location, pricing),
                new RideServiceabilityService(cityLocator, settings));
        req = request(17.41, 78.51, 17.45, 78.55);
        when(rideService.createRideWithFare(any(), any(), any(), any(), any())).thenReturn(new RideRequestEntity());
    }

    private static CreateRideRequest request(double pickupLat, double pickupLng, double dropLat, double dropLng) {
        return new CreateRideRequest("c1", pickupLat, pickupLng, "p", dropLat, dropLng, "d", "AUTO",
                null, null, null, null);
    }

    private static DownstreamUnavailableException down(String name) {
        return new DownstreamUnavailableException(name, DownstreamUnavailableException.Reason.FAILED, null);
    }

    private static PricingEstimateResponse fare(BigDecimal total) {
        return PricingEstimateResponse.ofFare(null, null, null, total, null, null, null, null, null);
    }

    private static PricingEstimateResponse fareWithPickupAllowed(BigDecimal total, Boolean pickupAllowed) {
        return new PricingEstimateResponse(null, null, null, Money.ofNullable(total, "INR"), null, null, null, null, null,
                "HYD", true, pickupAllowed, true, "z1", "Airport", "AIRPORT", null, null, null,
                null, null, null, null, null, "HYD");
    }

    private void cityFound(ServiceArea area) {
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(area));
    }

    private void routeAndFare() {
        when(location.getRoute(any(), any(), any(), any())).thenReturn(Optional.of(new RouteResponse(4.0, 10.0)));
        when(pricing.estimate(any())).thenReturn(fare(new BigDecimal("150.00")));
    }

    @Test
    void happyPath_passesResolvedFareToPersist() {
        routeAndFare();

        service.createRide(req);

        verify(rideService).createRideWithFare(req, new BigDecimal("150.00"), 4.0, null, null);
        ArgumentCaptor<PricingEstimateRequest> captor = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing).estimate(captor.capture());
        assertThat(captor.getValue().distanceKm()).isEqualTo(4.0);
        assertThat(captor.getValue().cityCode()).isNull();
    }

    @Test
    void aVehicleTypeOnboardedInConfigIsSentToPricingByItsCode() {
        routeAndFare();
        CreateRideRequest suv = new CreateRideRequest("c1", 17.41, 78.51, "p", 17.45, 78.55, "d", "suv xl",
                null, null, null, null);

        service.createRide(suv);

        ArgumentCaptor<PricingEstimateRequest> captor = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing).estimate(captor.capture());
        assertThat(captor.getValue().vehicleType()).isEqualTo("SUV_XL");
    }

    @Test
    void aBlankVehicleTypeBooksTheDefaultAndADisplayNameStillMapsToItsCode() {
        routeAndFare();
        service.createRide(new CreateRideRequest("c1", 17.41, 78.51, "p", 17.45, 78.55, "d", null, null, null, null, null));
        service.createRide(new CreateRideRequest("c1", 17.41, 78.51, "p", 17.45, 78.55, "d", "Cab Premium", null, null, null, null));

        ArgumentCaptor<PricingEstimateRequest> captor = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing, org.mockito.Mockito.times(2)).estimate(captor.capture());
        assertThat(captor.getAllValues()).extracting(PricingEstimateRequest::vehicleType)
                .containsExactly("CAB_ECONOMY", "CAB_PREMIUM");
    }

    @Test
    void aMalformedVehicleTypeIsRefusedAsABookingErrorBeforeAnyDownstreamCall() {
        CreateRideRequest bad = new CreateRideRequest("c1", 17.41, 78.51, "p", 17.45, 78.55, "d", "not a code!",
                null, null, null, null);

        assertThatThrownBy(() -> service.createRide(bad))
                .isInstanceOf(com.rider.rideservice.shared.exception.BookingException.class)
                .hasMessageContaining("Unknown vehicle type");
        verify(pricing, never()).estimate(any());
        verify(rideService, never()).createRideWithFare(any(), any(), any(), any(), any());
    }

    @Test
    void cityFound_isSentToPricingAndStoredOnTheRide() {
        cityFound(HYD);
        routeAndFare();

        service.createRide(req);

        ArgumentCaptor<PricingEstimateRequest> captor = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing).estimate(captor.capture());
        assertThat(captor.getValue().cityCode()).isEqualTo("HYD");
        verify(rideService).createRideWithFare(req, new BigDecimal("150.00"), 4.0, "HYD", null);
    }

    @Test
    void pricingOutage_stillCreatesRideWithNullFare() {
        when(location.getRoute(any(), any(), any(), any())).thenReturn(Optional.of(new RouteResponse(4.0, 10.0)));
        when(pricing.estimate(any())).thenThrow(down("pricing-service"));

        RideRequestEntity ride = service.createRide(req);

        assertThat(ride).isNotNull();
        verify(rideService).createRideWithFare(req, null, 4.0, null, null);
    }

    @Test
    void locationOutage_proceedsWithZeroDistanceEstimate() {
        when(location.getRoute(any(), any(), any(), any())).thenThrow(down("location-service"));
        when(pricing.estimate(any())).thenReturn(fare(new BigDecimal("99.00")));

        service.createRide(req);

        ArgumentCaptor<PricingEstimateRequest> captor = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing).estimate(captor.capture());
        assertThat(captor.getValue().distanceKm()).isZero();
        verify(rideService).createRideWithFare(req, new BigDecimal("99.00"), null, null, null);
    }

    @Test
    void bothDown_stillCreatesRide() {
        when(location.getRoute(any(), any(), any(), any())).thenThrow(down("location-service"));
        when(pricing.estimate(any())).thenThrow(down("pricing-service"));

        service.createRide(req);

        verify(rideService).createRideWithFare(req, null, null, null, null);
    }

    @Test
    void outsideEveryCity_withEnforceOn_isRefusedBeforeAnyHttpCall() {
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());
        when(settings.serviceabilityEnforced(isNull(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.createRide(req))
                .isInstanceOf(RideNotServiceableException.class)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_NOT_SERVICEABLE);
        verify(location, never()).getRoute(any(), any(), any(), any());
        verify(pricing, never()).estimate(any());
        verify(rideService, never()).createRideWithFare(any(), any(), any(), any(), any());
    }

    @Test
    void outsideEveryCity_withEnforceOff_isBookedWithoutACity() {
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.outside());
        routeAndFare();

        service.createRide(req);

        verify(rideService).createRideWithFare(req, new BigDecimal("150.00"), 4.0, null, null);
    }

    @Test
    void unknownCity_neverRefuses_evenWhenEnforceIsOn() {
        when(settings.serviceabilityEnforced(any(), any())).thenReturn(true);
        routeAndFare();

        service.createRide(req);

        verify(rideService).createRideWithFare(req, new BigDecimal("150.00"), 4.0, null, null);
    }

    @Test
    void pickupRestrictedByPricing_withEnforceOn_isRefused() {
        cityFound(HYD);
        when(settings.serviceabilityEnforced("HYD", null)).thenReturn(true);
        when(location.getRoute(any(), any(), any(), any())).thenReturn(Optional.of(new RouteResponse(4.0, 10.0)));
        when(pricing.estimate(any())).thenReturn(fareWithPickupAllowed(new BigDecimal("150.00"), false));

        assertThatThrownBy(() -> service.createRide(req))
                .isInstanceOf(RideNotServiceableException.class)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_PICKUP_RESTRICTED);
        verify(rideService, never()).createRideWithFare(any(), any(), any(), any(), any());
    }

    @Test
    void pickupRestrictedByPricing_withEnforceOff_isBooked() {
        cityFound(HYD);
        when(location.getRoute(any(), any(), any(), any())).thenReturn(Optional.of(new RouteResponse(4.0, 10.0)));
        when(pricing.estimate(any())).thenReturn(fareWithPickupAllowed(new BigDecimal("150.00"), false));

        service.createRide(req);

        verify(rideService).createRideWithFare(req, new BigDecimal("150.00"), 4.0, "HYD", null);
    }

    @Test
    void theRideOrganizationIsUsedForTheCityLookup() {
        routeAndFare();

        service.createRide(req);

        // no signed-in caller in this unit test: the locator resolves the organization from the request (null here)
        verify(cityLocator).locate(17.41, 78.51, null);
        verify(settings, never()).serviceabilityEnforced(anyString(), anyString());
    }

    @Test
    void noHttpCallIsMadeInsideATransaction() {
        AtomicBoolean txDuringHttp = new AtomicBoolean(false);
        when(location.getRoute(any(), any(), any(), any())).thenAnswer(i -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) txDuringHttp.set(true);
            return Optional.of(new RouteResponse(1.0, 1.0));
        });
        when(pricing.estimate(any())).thenAnswer(i -> {
            if (TransactionSynchronizationManager.isActualTransactionActive()) txDuringHttp.set(true);
            return fare(new BigDecimal("10.00"));
        });

        service.createRide(req);

        assertThat(txDuringHttp).isFalse();
    }
}
