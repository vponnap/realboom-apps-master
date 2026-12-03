package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.TooManyAttemptsException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Closes a real gap found while wiring the driver app's trip lifecycle: otp/otpVerified have
 * existed on RideRequestEntity since this service was built, but until now nothing ever
 * generated or verified a value. Proves: assignDriver stamps a real 4-digit otp (and re-stamps a
 * fresh one on reassignment — a ride reassigned after a driver cancellation must not keep a code
 * the old driver already saw), startRide accepts a matching otp and marks otpVerified, a
 * mismatched otp is rejected with BookingException and does NOT transition the ride, and a
 * missing/blank otp is rejected (CAB-09: it used to skip verification), and wrong tries are counted
 * per ride with a cooldown lock after the configured limit.
 */
class RideServiceOtpTest {

    private static final String RIDE_ID = "ride-1";
    private static final String CUSTOMER_ID = "cust-1";

    private RideRequestRepository rideRequestRepository;
    private RideLockService rideLockService;
    private RideService rideService;

    @BeforeEach
    void setUp() {
        rideRequestRepository = mock(RideRequestRepository.class);
        rideLockService = mock(RideLockService.class);

        when(rideLockService.withLock(eq(RIDE_ID), any()))
                .thenAnswer(invocation -> ((java.util.function.Supplier<?>) invocation.getArgument(1)).get());
        when(rideRequestRepository.save(any(RideRequestEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        rideService = new RideService(
                rideRequestRepository,
                mock(TripHistoryRepository.class),
                new RideStateMachine(),
                mock(RideLifecycleLogger.class),
                rideLockService,
                mock(RideEventPublisher.class),
                mock(PricingServiceClient.class),
                mock(DispatchServiceClient.class),
                mock(LocationServiceClient.class),
                mock(NmsServiceClient.class),
                new RideSettings(new RideServiceProperties(null, null, null, null, new RideServiceProperties.StartOtp(5, 10))),
                mock(EventBusPublisher.class)
        );
    }

    private RideRequestEntity rideAt(RideStatus status) {
        return RideRequestEntity.builder()
                .id(RIDE_ID)
                .customerId(CUSTOMER_ID)
                .status(status)
                .build();
    }

    @Test
    void assignDriver_stampsARealFourDigitOtp() {
        when(rideRequestRepository.findById(RIDE_ID))
                .thenReturn(Optional.of(rideAt(RideStatus.SEARCHING)));

        RideRequestEntity result = rideService.assignDriver(RIDE_ID, "drv-1");

        assertThat(result.getOtp()).isNotNull().hasSize(4).containsOnlyDigits();
        assertThat(result.getOtpVerified()).isFalse();
    }

    @Test
    void assignDriver_reassignment_stampsAFreshOtp() {
        RideRequestEntity ride = rideAt(RideStatus.SEARCHING);
        ride.setOtp("1234");
        ride.setOtpVerified(true);
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.assignDriver(RIDE_ID, "drv-2");

        assertThat(result.getOtp()).isNotEqualTo("1234");
        assertThat(result.getOtpVerified()).isFalse();
    }

    @Test
    void startRide_correctOtp_verifiesAndTransitions() {
        RideRequestEntity ride = rideAt(RideStatus.DRIVER_AT_PICKUP);
        ride.setOtp("4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.startRide(RIDE_ID, "4321");

        assertThat(result.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(ride.getOtpVerified()).isTrue();
    }

    @Test
    void startRide_correctOtp_whenArrivalSignalsWereMissed_catchesUpAndStarts() {
        RideRequestEntity ride = rideAt(RideStatus.DRIVER_ACCEPTED);
        ride.setOtp("4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.startRide(RIDE_ID, "4321");

        assertThat(result.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(ride.getOtpVerified()).isTrue();
    }

    @Test
    void startRide_correctOtp_whenOnlyArrivedSignalWasMissed_catchesUpAndStarts() {
        RideRequestEntity ride = rideAt(RideStatus.DRIVER_ARRIVING);
        ride.setOtp("4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.startRide(RIDE_ID, "4321");

        assertThat(result.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
    }

    /** Emulates the atomic SQL update of RideRequestRepository#recordFailedOtpAttempt on the in-memory ride. */
    private RideRequestEntity prepareStatefulRide(RideRequestEntity ride) {
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));
        when(rideRequestRepository.recordFailedOtpAttempt(anyString(), anyInt(), any(LocalDateTime.class)))
                .thenAnswer(invocation -> {
                    int max = invocation.getArgument(1);
                    LocalDateTime until = invocation.getArgument(2);
                    ride.setOtpFailedAttempts(ride.getOtpFailedAttempts() + 1);
                    if (ride.getOtpFailedAttempts() >= max) {
                        ride.setOtpLockedUntil(until);
                    }
                    return 1;
                });
        when(rideRequestRepository.resetOtpAttempts(RIDE_ID)).thenAnswer(invocation -> {
            ride.setOtpFailedAttempts(0);
            ride.setOtpLockedUntil(null);
            return 1;
        });
        return ride;
    }

    @Test
    void startRide_missingOtp_isRejectedWith400AndNeverTransitions() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp("4321");

        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, null))
                .isInstanceOf(BookingException.class).hasMessageContaining("required");
        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "  "))
                .isInstanceOf(BookingException.class).hasMessageContaining("required");

        assertThat(ride.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(ride.getOtpVerified()).isFalse();
        verify(rideRequestRepository, never()).recordFailedOtpAttempt(anyString(), anyInt(), any());
    }

    @Test
    void startRide_wrongOtp_isRejectedCountedAndNeverEchoesTheOtp() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp("4321");

        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "0000"))
                .isInstanceOf(BookingException.class)
                .hasMessageContaining("4 attempt(s) left")
                .hasMessageNotContaining("4321").hasMessageNotContaining("0000");

        assertThat(ride.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(ride.getOtpVerified()).isFalse();
        assertThat(ride.getOtpFailedAttempts()).isEqualTo(1);
    }

    @Test
    void startRide_fifthWrongOtp_locksStart_andCorrectOtpIsThenRefusedWith429() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp("4321");

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "0000")).isInstanceOf(BookingException.class);
        }
        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "0000"))
                .isInstanceOf(TooManyAttemptsException.class)
                .satisfies(e -> assertThat(((TooManyAttemptsException) e).getRetryAfterSeconds()).isBetween(1L, 600L));
        assertThat(ride.getOtpLockedUntil()).isAfter(LocalDateTime.now());

        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "4321"))
                .isInstanceOf(TooManyAttemptsException.class);
        assertThat(ride.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(ride.getOtpVerified()).isFalse();
    }

    @Test
    void startRide_afterLockoutExpires_counterResetsAndCorrectOtpStarts() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp("4321");
        ride.setOtpFailedAttempts(5);
        ride.setOtpLockedUntil(LocalDateTime.now().minusMinutes(1));

        RideRequestEntity result = rideService.startRide(RIDE_ID, "4321");

        assertThat(result.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(ride.getOtpFailedAttempts()).isZero();
        assertThat(ride.getOtpLockedUntil()).isNull();
    }

    @Test
    void startRide_afterLockoutExpires_aWrongTryStartsCountingFromOneAgain() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp("4321");
        ride.setOtpFailedAttempts(5);
        ride.setOtpLockedUntil(LocalDateTime.now().minusMinutes(1));

        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "0000"))
                .isInstanceOf(BookingException.class).hasMessageContaining("4 attempt(s) left");
        assertThat(ride.getOtpFailedAttempts()).isEqualTo(1);
        assertThat(ride.getOtpLockedUntil()).isNull();
    }

    @Test
    void startRide_correctOtpAfterSomeWrongTries_resetsTheCounter() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp("4321");
        ride.setOtpFailedAttempts(3);

        rideService.startRide(RIDE_ID, "4321");

        assertThat(ride.getOtpFailedAttempts()).isZero();
        assertThat(ride.getOtpVerified()).isTrue();
    }

    @Test
    void startRide_rideWithNoOtpOnFile_cannotBeStartedWithAnyValue() {
        RideRequestEntity ride = prepareStatefulRide(rideAt(RideStatus.DRIVER_AT_PICKUP));
        ride.setOtp(null);

        assertThatThrownBy(() -> rideService.startRide(RIDE_ID, "0000")).isInstanceOf(BookingException.class);
        assertThat(ride.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
    }
}
