package com.rider.rideservice.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.ScheduleRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.serviceability.DropOutsideAreaPolicy;
import com.rider.rideservice.serviceability.RideNotServiceableException;
import com.rider.rideservice.serviceability.RideServiceabilityService;
import com.rider.rideservice.serviceability.ServiceabilityConstants;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.time.RideTimeProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static com.rider.rideservice.service.FareQuoterFixtures.noQuote;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Scheduling a ride resolves and stores the pickup city and applies the same location refusals as booking now. */
class ScheduledRideServiceabilityTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final LocalDateTime LATER = LocalDateTime.of(2030, 1, 2, 10, 0);
    private static final ServiceArea HYD = new ServiceArea("HYD", "Hyderabad", "METRO", "Asia/Kolkata", "LIVE",
            new GeoPoint(17.4, 78.5), 10.0, List.of(), "org-a");

    private RideRequestRepository repository;
    private CityLocator locator;
    private RideSettings settings;
    private ScheduledRideService service;

    @BeforeEach
    void setUp() {
        repository = mock(RideRequestRepository.class);
        locator = mock(CityLocator.class);
        settings = mock(RideSettings.class);
        when(settings.dropOutsideArea(any(), any())).thenReturn(DropOutsideAreaPolicy.ALLOW);
        when(repository.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new ScheduledRideService(repository, mock(RideStateMachine.class), mock(RideLifecycleLogger.class),
                mock(RideService.class), settings, Clock.fixed(NOW, ZoneOffset.UTC),
                new RideTimeProperties("Asia/Kolkata"), mock(PlatformTransactionManager.class),
                new RideServiceabilityService(locator, settings), noQuote());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("c1", "CUSTOMER", "org-a"), null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static ScheduleRideRequest request(double dropLat, double dropLng) {
        return new ScheduleRideRequest("c1", 17.41, 78.51, "p", dropLat, dropLng, "d", "CAB_ECONOMY", LATER,
                "Cash", null);
    }

    @Test
    void cityFound_isStoredOnTheScheduledRide_lookedUpForTheCallerOrganization() {
        when(locator.locate(17.41, 78.51, "org-a")).thenReturn(CityLookup.found(HYD));

        RideRequestEntity saved = service.scheduleRide(request(17.42, 78.52));

        assertThat(saved.getCityCode()).isEqualTo("HYD");
        assertThat(saved.getTenantId()).isEqualTo("org-a");
        assertThat(saved.getStatus()).isEqualTo(RideStatus.SCHEDULED);
    }

    @Test
    void theOperatorChosenAtSchedulingIsStored_andAnAreaNoFranchiseServesSavesNothing() {
        com.rider.rideservice.operator.RideOperatorResolver operators = mock(com.rider.rideservice.operator.RideOperatorResolver.class);
        ScheduledRideService withOperators = new ScheduledRideService(repository, mock(RideStateMachine.class), mock(RideLifecycleLogger.class),
                mock(RideService.class), settings, Clock.fixed(NOW, ZoneOffset.UTC),
                new RideTimeProperties("Asia/Kolkata"), mock(PlatformTransactionManager.class),
                new RideServiceabilityService(locator, settings, operators), noQuote());
        CityLookup found = CityLookup.found(HYD);
        when(locator.locate(17.41, 78.51, "org-a")).thenReturn(found);
        when(operators.resolve(org.mockito.ArgumentMatchers.eq("org-a"), org.mockito.ArgumentMatchers.eq(found), any(), any())).thenReturn(com.rider.rideservice.operator.SaleOperator.franchise("f-7"));

        RideRequestEntity saved = withOperators.scheduleRide(request(17.42, 78.52));

        assertThat(saved.getOperatorType()).isEqualTo("FRANCHISE");
        assertThat(saved.getOperatorId()).isEqualTo("f-7");

        when(operators.resolve(org.mockito.ArgumentMatchers.eq("org-a"), org.mockito.ArgumentMatchers.eq(found), any(), any())).thenThrow(new RideNotServiceableException(
                ServiceabilityConstants.RIDE_AREA_NOT_SERVED, ServiceabilityConstants.MESSAGE_AREA_NOT_SERVED));
        org.mockito.Mockito.clearInvocations(repository);
        assertThatThrownBy(() -> withOperators.scheduleRide(request(17.42, 78.52)))
                .isInstanceOf(RideNotServiceableException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void outside_withEnforceOn_isRefusedAndNothingIsSaved() {
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(CityLookup.outside());
        when(settings.serviceabilityEnforced(null, "org-a")).thenReturn(true);

        assertThatThrownBy(() -> service.scheduleRide(request(17.42, 78.52)))
                .isInstanceOf(RideNotServiceableException.class)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_NOT_SERVICEABLE);
        verify(repository, never()).save(any());
    }

    @Test
    void dropOutside_withBlock_isRefused() {
        when(locator.locate(anyDouble(), anyDouble(), eq("org-a"))).thenReturn(CityLookup.found(HYD));
        when(settings.serviceabilityEnforced("HYD", "org-a")).thenReturn(true);
        when(settings.dropOutsideArea("HYD", "org-a")).thenReturn(DropOutsideAreaPolicy.BLOCK);

        assertThatThrownBy(() -> service.scheduleRide(request(19.0, 80.0)))
                .isInstanceOf(RideNotServiceableException.class)
                .extracting(e -> ((RideNotServiceableException) e).getErrorCode())
                .isEqualTo(ServiceabilityConstants.RIDE_DROP_OUTSIDE_AREA);
    }

    @Test
    void unknownCity_neverRefuses() {
        when(locator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
        when(settings.serviceabilityEnforced(any(), any())).thenReturn(true);

        RideRequestEntity saved = service.scheduleRide(request(19.0, 80.0));

        assertThat(saved.getCityCode()).isNull();
    }

    @Test
    void pastTime_isRejectedBeforeTheCityLookup() {
        ScheduleRideRequest past = new ScheduleRideRequest("c1", 17.41, 78.51, "p", 17.42, 78.52, "d",
                "CAB_ECONOMY", LocalDateTime.of(2029, 1, 1, 10, 0), "Cash", null);

        assertThatThrownBy(() -> service.scheduleRide(past)).isInstanceOf(BookingException.class);
        verify(locator, never()).locate(anyDouble(), anyDouble(), any());
    }

    @Test
    void reschedule_readsTheAdvanceWindowForTheRideCity() {
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").status(RideStatus.SCHEDULED)
                .cityCode("HYD").tenantId("org-a").scheduledAt(LATER).build();
        when(repository.findById("r1")).thenReturn(Optional.of(ride));
        when(settings.scheduledRide("HYD", "org-a")).thenReturn(new RideServiceProperties.ScheduledRide(30, 2));

        assertThatThrownBy(() -> service.reschedule("r1", "c1", LocalDateTime.of(2030, 1, 5, 10, 0)))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("2 days");
    }
}
