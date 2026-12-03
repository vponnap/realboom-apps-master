package com.rider.rideservice.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.client.dto.RouteResponse;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.ScheduleRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.serviceability.DropOutsideAreaPolicy;
import com.rider.rideservice.serviceability.RideServiceabilityService;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.time.RideTimeProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A scheduled ride carries a quoted fare and distance, so the driver never sees a 0 fare (QA defect, driver app). */
class ScheduledRideFareTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final LocalDateTime LATER = LocalDateTime.of(2030, 1, 2, 10, 0);

    private RideRequestRepository repository;
    private LocationServiceClient location;
    private PricingServiceClient pricing;
    private RideService rideService;
    private ScheduledRideService service;

    @BeforeEach
    void setUp() {
        repository = mock(RideRequestRepository.class);
        location = mock(LocationServiceClient.class);
        pricing = mock(PricingServiceClient.class);
        rideService = mock(RideService.class);
        RideStateMachine stateMachine = mock(RideStateMachine.class);
        CityLocator locator = mock(CityLocator.class);
        RideSettings settings = mock(RideSettings.class);
        when(settings.dropOutsideArea(any(), any())).thenReturn(DropOutsideAreaPolicy.ALLOW);
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        when(repository.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(stateMachine.transition(RideStatus.SCHEDULED, "scheduled_activated")).thenReturn(RideStatus.CREATED);
        service = new ScheduledRideService(repository, stateMachine, mock(RideLifecycleLogger.class), rideService,
                settings, Clock.fixed(NOW, ZoneOffset.UTC), new RideTimeProperties("Asia/Kolkata"),
                mock(PlatformTransactionManager.class), new RideServiceabilityService(locator, settings),
                new RideFareQuoter(location, pricing));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("c1", "CUSTOMER", "org-a"), null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static ScheduleRideRequest request() {
        return new ScheduleRideRequest("c1", 17.41, 78.51, "p", 17.45, 78.55, "d", "CAB_ECONOMY", LATER, "Cash", null);
    }

    private static PricingEstimateResponse fare(String total) {
        return PricingEstimateResponse.ofFare(null, null, null, new BigDecimal(total), null, null, null, null, null);
    }

    private static DownstreamUnavailableException down(String name) {
        return new DownstreamUnavailableException(name, DownstreamUnavailableException.Reason.FAILED, null);
    }

    @Test
    void schedulingStoresTheQuotedFareRoundedAndTheRouteDistance() {
        when(location.getRoute(17.41, 78.51, 17.45, 78.55)).thenReturn(Optional.of(new RouteResponse(7.5, 18.0)));
        when(pricing.estimate(any())).thenReturn(fare("182.456"));

        RideRequestEntity saved = service.scheduleRide(request());

        assertThat(saved.getStatus()).isEqualTo(RideStatus.SCHEDULED);
        assertThat(saved.getEstimatedFare()).isEqualByComparingTo("182.46");
        assertThat(saved.getEstimatedFare().scale()).isEqualTo(2);
        assertThat(saved.getDistanceKm()).isEqualTo(7.5);
        ArgumentCaptor<PricingEstimateRequest> sent = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing).estimate(sent.capture());
        assertThat(sent.getValue().distanceKm()).isEqualTo(7.5);
        assertThat(sent.getValue().durationMinutes()).isEqualTo(18.0);
        assertThat(sent.getValue().userId()).isEqualTo("c1");
        assertThat(sent.getValue().vehicleType()).isEqualTo("CAB_ECONOMY");
    }

    @Test
    void pricingDown_theRideIsStillScheduledWithoutAFare() {
        when(location.getRoute(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(new RouteResponse(7.5, 18.0)));
        when(pricing.estimate(any())).thenThrow(down("pricing"));

        RideRequestEntity saved = service.scheduleRide(request());

        assertThat(saved.getStatus()).isEqualTo(RideStatus.SCHEDULED);
        assertThat(saved.getEstimatedFare()).isNull();
        assertThat(saved.getDistanceKm()).isEqualTo(7.5);
        verify(repository).save(any(RideRequestEntity.class));
    }

    @Test
    void locationDown_quotesWithoutDistance() {
        when(location.getRoute(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenThrow(down("location"));
        when(pricing.estimate(any())).thenReturn(fare("90"));

        RideRequestEntity saved = service.scheduleRide(request());

        assertThat(saved.getEstimatedFare()).isEqualByComparingTo("90.00");
        assertThat(saved.getDistanceKm()).isNull();
    }

    private void dueRide(BigDecimal estimatedFare, Double distanceKm) {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").tenantId("org-a")
                .cityCode("HYD").vehicleType("CAB_ECONOMY").pickupLat(17.41).pickupLng(78.51)
                .dropLat(17.45).dropLng(78.55).status(RideStatus.SCHEDULED).scheduledAt(LATER)
                .estimatedFare(estimatedFare).distanceKm(distanceKm).build();
        when(repository.findByStatusAndScheduledAtBefore(eq(RideStatus.SCHEDULED), any())).thenReturn(List.of(ride));
        when(repository.findById("r1")).thenReturn(Optional.of(ride));
        when(repository.transitionStatusIfCurrent("r1", RideStatus.SCHEDULED, RideStatus.CREATED)).thenAnswer(inv -> {
            ride.setStatus(RideStatus.CREATED);
            return 1;
        });
    }

    private RideRequestEntity searchedRide() {
        ArgumentCaptor<RideRequestEntity> captor = ArgumentCaptor.forClass(RideRequestEntity.class);
        verify(rideService).startSearch(captor.capture());
        return captor.getValue();
    }

    @Test
    void activationFillsAMissingFareBeforeTheSearchStarts() {
        dueRide(null, null);
        when(location.getRoute(17.41, 78.51, 17.45, 78.55)).thenReturn(Optional.of(new RouteResponse(6.0, 15.0)));
        when(pricing.estimate(any())).thenReturn(fare("150.5"));

        service.activateDueScheduledRides();

        RideRequestEntity searched = searchedRide();
        assertThat(searched.getStatus()).isEqualTo(RideStatus.CREATED);
        assertThat(searched.getEstimatedFare()).isEqualByComparingTo("150.50");
        assertThat(searched.getDistanceKm()).isEqualTo(6.0);
        ArgumentCaptor<PricingEstimateRequest> sent = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(pricing).estimate(sent.capture());
        assertThat(sent.getValue().cityCode()).isEqualTo("HYD");
    }

    @Test
    void activationKeepsAnExistingFareAndNeverRequotes() {
        dueRide(new BigDecimal("120.00"), 5.0);

        service.activateDueScheduledRides();

        RideRequestEntity searched = searchedRide();
        assertThat(searched.getEstimatedFare()).isEqualByComparingTo("120.00");
        assertThat(searched.getDistanceKm()).isEqualTo(5.0);
        verify(pricing, never()).estimate(any());
        verify(location, never()).getRoute(anyDouble(), anyDouble(), anyDouble(), anyDouble());
    }

    @Test
    void activationWithPricingStillDown_startsTheSearchWithoutAFare() {
        dueRide(null, null);
        when(location.getRoute(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenReturn(Optional.empty());
        when(pricing.estimate(any())).thenThrow(down("pricing"));

        service.activateDueScheduledRides();

        RideRequestEntity searched = searchedRide();
        assertThat(searched.getEstimatedFare()).isNull();
        assertThat(searched.getStatus()).isEqualTo(RideStatus.CREATED);
    }
}
