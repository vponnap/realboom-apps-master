package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.EarlyDropSettings;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.config.TripLocationSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.support.MutableClock;
import com.rider.rideservice.trip.DriverPositionResolver;
import com.rider.rideservice.websocket.RideEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * A real {@link RideService} (state machine, completion path, payment path) over an in-memory ride store, with every
 * outbound collaborator mocked, for the trip-location and early-drop tests.
 */
final class TripTestFixture {

    static final String RIDE_ID = "ride-1";
    static final String CUSTOMER_ID = "cust-1";
    static final String DRIVER_ID = "drv-1";
    static final String TENANT = "org-a";
    static final String CITY = "BLR";
    static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");
    /** Pickup and drop about 3.3 km apart. */
    static final double PICKUP_LAT = 12.9716;
    static final double PICKUP_LNG = 77.5946;
    static final double DROP_LAT = 13.0016;
    static final double DROP_LNG = 77.5946;

    static final AuthPrincipal DRIVER = new AuthPrincipal(DRIVER_ID, "DRIVER", TENANT);
    static final AuthPrincipal OTHER_DRIVER = new AuthPrincipal("drv-2", "DRIVER", TENANT);
    static final AuthPrincipal CUSTOMER = new AuthPrincipal(CUSTOMER_ID, "CUSTOMER", TENANT);
    static final AuthPrincipal OTHER_CUSTOMER = new AuthPrincipal("cust-2", "CUSTOMER", TENANT);

    final Map<String, RideRequestEntity> store = new HashMap<>();
    final RideRequestRepository repo = mock(RideRequestRepository.class);
    final TripHistoryRepository tripHistory = mock(TripHistoryRepository.class);
    final RideLifecycleLogger logger = mock(RideLifecycleLogger.class);
    final RideEventPublisher publisher = mock(RideEventPublisher.class);
    final NmsServiceClient nms = mock(NmsServiceClient.class);
    final LocationServiceClient location = mock(LocationServiceClient.class);
    final PricingServiceClient pricing = mock(PricingServiceClient.class);
    final DispatchServiceClient dispatch = mock(DispatchServiceClient.class);
    final RideLockService lock = mock(RideLockService.class);
    final RideStateMachine stateMachine = new RideStateMachine();
    final RideSettings settings = spy(new RideSettings(new RideServiceProperties(null, null, null, null, null)));
    final MutableClock clock = new MutableClock(NOW);
    final RideService rideService;
    final DriverPositionResolver positionResolver;
    final TripFareResolver fareResolver;
    final WaitingRateResolver waitingRates = mock(WaitingRateResolver.class);
    final RideDisputes disputes;

    TripTestFixture() {
        when(lock.withLock(anyString(), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(repo.save(any(RideRequestEntity.class))).thenAnswer(inv -> {
            RideRequestEntity r = inv.getArgument(0);
            store.put(r.getId(), r);
            return r;
        });
        when(repo.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<String>getArgument(0))));
        when(tripHistory.findByRideId(anyString())).thenReturn(Optional.empty());
        rideService = new RideService(repo, tripHistory, stateMachine, logger, lock, publisher,
                pricing, dispatch, location, nms, settings,
                mock(EventBusPublisher.class), clock);
        disputes = new RideDisputes(rideService, publisher);
        when(waitingRates.rateFor(any())).thenReturn(BigDecimal.ZERO);
        positionResolver = new DriverPositionResolver(location, clock);
        fareResolver = new TripFareResolver(pricing, location);
        when(location.getDriverPosition(anyString(), any())).thenReturn(Optional.empty());
        locationRules(false, true);
        earlyDropRules(60, EarlyDropTimeoutAction.ACCEPT);
    }

    void locationRules(boolean enforce, boolean overrideAllowed) {
        doReturn(new TripLocationSettings(500, 300, enforce, 60, overrideAllowed)).when(settings).tripLocation(CITY, TENANT);
    }

    void earlyDropRules(int timeoutSeconds, EarlyDropTimeoutAction action) {
        doReturn(new EarlyDropSettings(timeoutSeconds, action)).when(settings).earlyDrop(CITY, TENANT);
    }

    RideRequestEntity ride(RideStatus status) {
        RideRequestEntity r = RideRequestEntity.builder().id(RIDE_ID).customerId(CUSTOMER_ID).driverId(DRIVER_ID)
                .tenantId(TENANT).cityCode(CITY).status(status).vehicleType("CAB_ECONOMY")
                .pickupLat(PICKUP_LAT).pickupLng(PICKUP_LNG).pickupAddress("MG Road")
                .dropLat(DROP_LAT).dropLng(DROP_LNG).dropAddress("Hebbal")
                .estimatedFare(new BigDecimal("180.00")).otp("1234").build();
        store.put(RIDE_ID, r);
        return r;
    }

    RideRequestEntity current() {
        return store.get(RIDE_ID);
    }
}
