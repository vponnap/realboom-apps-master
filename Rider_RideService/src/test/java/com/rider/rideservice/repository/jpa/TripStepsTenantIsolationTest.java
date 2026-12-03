package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.DriverTripService;
import com.rider.rideservice.service.EarlyDropService;
import com.rider.rideservice.service.RideLifecycleLogger;
import com.rider.rideservice.service.RideLockService;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.service.TripFareResolver;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.trip.DriverPositionResolver;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Organization A can never drive organization B's ride: arrive, start, complete, and request / accept / decline an early
 * drop all find no ride (404) through the real organization-scoped repository, even when the caller's user id is the
 * ride's driver or customer, and the ride is left untouched.
 */
@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@Import(RideRequestRepositoryImpl.class)
class TripStepsTenantIsolationTest {

    private static final String DRIVER_ID = "d1";
    private static final String CUSTOMER_ID = "c1";

    @Autowired RideRequestRepositoryImpl rides;
    @Autowired PlatformTransactionManager transactionManager;

    private RideEventPublisher publisher;
    private NmsServiceClient nms;
    private LocationServiceClient location;
    private PricingServiceClient pricing;
    private DriverTripService driverTrip;
    private EarlyDropService earlyDrop;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        RideLockService lock = mock(RideLockService.class);
        when(lock.withLock(anyString(), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        publisher = mock(RideEventPublisher.class);
        nms = mock(NmsServiceClient.class);
        location = mock(LocationServiceClient.class);
        pricing = mock(PricingServiceClient.class);
        RideStateMachine stateMachine = new RideStateMachine();
        RideSettings settings = new RideSettings(new RideServiceProperties(null, null, null, null, null));
        RideLifecycleLogger logger = mock(RideLifecycleLogger.class);
        RideService rideService = new RideService(rides, mock(TripHistoryRepository.class), stateMachine, logger, lock,
                publisher, pricing, mock(DispatchServiceClient.class), location, nms, settings,
                mock(EventBusPublisher.class));
        DriverPositionResolver positions = new DriverPositionResolver(location, Clock.systemUTC());
        TripFareResolver fares = new TripFareResolver(pricing, location);
        driverTrip = new DriverTripService(rideService, stateMachine, positions, settings, logger, fares,
                mock(com.rider.rideservice.service.WaitingRateResolver.class),
                new com.rider.rideservice.service.RideDisputes(rideService, publisher));
        earlyDrop = new EarlyDropService(rideService, rides, stateMachine, lock, logger, publisher, nms, settings,
                positions, Clock.systemUTC(), transactionManager, fares);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void orgBRide(String id, RideStatus status) {
        rides.save(RideRequestEntity.builder().id(id).customerId(CUSTOMER_ID).driverId(DRIVER_ID).tenantId("org-b")
                .cityCode("BLR").status(status).vehicleType("CAB_ECONOMY")
                .pickupLat(12.97).pickupLng(77.59).dropLat(13.0).dropLng(77.59)
                .estimatedFare(new BigDecimal("180.00")).otp("1234").createdAt(LocalDateTime.now()).build());
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private void assertHiddenAndUntouched(String rideId, RideStatus status, ThrowingCallable call) {
        assertThatThrownBy(call).as(rideId).isInstanceOf(NotFoundException.class);
        SecurityContextHolder.clearContext();
        assertThat(rides.findById(rideId).orElseThrow().getStatus()).as(rideId).isEqualTo(status);
    }

    @Test
    void orgADriver_cannotArriveStartOrCompleteOrgBsRide() {
        AuthPrincipal orgADriver = new AuthPrincipal(DRIVER_ID, "DRIVER", "org-a");
        orgBRide("arriving", RideStatus.DRIVER_ACCEPTED);
        orgBRide("arrived", RideStatus.DRIVER_ARRIVING);
        orgBRide("start", RideStatus.DRIVER_AT_PICKUP);
        orgBRide("complete", RideStatus.RIDE_STARTED);

        as(orgADriver);
        assertHiddenAndUntouched("arriving", RideStatus.DRIVER_ACCEPTED,
                () -> driverTrip.driverArriving("arriving", orgADriver, null));
        as(orgADriver);
        assertHiddenAndUntouched("arrived", RideStatus.DRIVER_ARRIVING,
                () -> driverTrip.driverArrived("arrived", orgADriver, null));
        as(orgADriver);
        assertHiddenAndUntouched("start", RideStatus.DRIVER_AT_PICKUP,
                () -> driverTrip.startRide("start", "1234", orgADriver, null));
        as(orgADriver);
        assertHiddenAndUntouched("complete", RideStatus.RIDE_STARTED,
                () -> driverTrip.completeRide("complete", null, orgADriver, null));

        verifyNoInteractions(publisher, nms, location, pricing);
    }

    @Test
    void orgA_cannotRequestAcceptOrDeclineAnEarlyDropOnOrgBsRide() {
        AuthPrincipal orgADriver = new AuthPrincipal(DRIVER_ID, "DRIVER", "org-a");
        AuthPrincipal orgACustomer = new AuthPrincipal(CUSTOMER_ID, "CUSTOMER", "org-a");
        orgBRide("started", RideStatus.RIDE_STARTED);
        orgBRide("waiting", RideStatus.EARLY_DROP_REQUESTED);

        as(orgADriver);
        assertHiddenAndUntouched("started", RideStatus.RIDE_STARTED, () -> earlyDrop.request("started", orgADriver, null));
        as(orgACustomer);
        assertHiddenAndUntouched("waiting", RideStatus.EARLY_DROP_REQUESTED, () -> earlyDrop.accept("waiting", orgACustomer));
        as(orgACustomer);
        assertHiddenAndUntouched("waiting", RideStatus.EARLY_DROP_REQUESTED, () -> earlyDrop.decline("waiting", orgACustomer));

        verifyNoInteractions(publisher, nms, location, pricing);
    }

    @Test
    void theSameCallsWork_forTheRidesOwnOrganization() {
        AuthPrincipal orgBDriver = new AuthPrincipal(DRIVER_ID, "DRIVER", "org-b");
        orgBRide("own", RideStatus.DRIVER_ACCEPTED);
        as(orgBDriver);

        assertThat(driverTrip.driverArriving("own", orgBDriver, null).getStatus()).isEqualTo(RideStatus.DRIVER_ARRIVING);
    }

    @Test
    void theUnscopedLookup_isOnlyForCallersThatCheckTheOrganizationThemselves() {
        orgBRide("b-ride", RideStatus.RIDE_STARTED);
        as(new AuthPrincipal("x", "CUSTOMER", "org-a"));

        assertThat(rides.findById("b-ride")).isEmpty();
        assertThat(rides.findByIdIgnoringTenant("b-ride")).get().extracting(RideRequestEntity::getTenantId)
                .isEqualTo("org-b");
        assertThat(rides.findByIdIgnoringTenant("missing")).isEmpty();
    }
}
