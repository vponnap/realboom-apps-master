package com.rider.rideservice.service;

import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.exception.BookingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The no-driver timeout: a ride nobody accepted within {@code ride.search.noDriverTimeoutSeconds} (default 240 s, per
 * city) ends as NO_DRIVER, the customer gets the NO_DRIVER frame and the NO_DRIVER_FOUND push, and the sweep is
 * idempotent and leaves rides that moved on alone.
 */
class NoDriverTimeoutServiceTest {

    private TripTestFixture f;
    private NoDriverTimeoutService service;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        now = LocalDateTime.now(f.clock);
        when(f.repo.findSearchesStartedBefore(any(LocalDateTime.class), anyInt())).thenAnswer(inv -> f.store.values()
                .stream().filter(r -> r.getStatus() == RideStatus.SEARCHING).toList());
        service = new NoDriverTimeoutService(f.rideService, f.repo, f.stateMachine, f.lock, f.logger, f.publisher,
                f.settings, f.clock, mock(PlatformTransactionManager.class));
    }

    private RideRequestEntity searchingFor(long seconds) {
        RideRequestEntity ride = f.ride(RideStatus.SEARCHING);
        ride.setDriverId(null);
        ride.setCreatedAt(now.minusSeconds(seconds + 30));
        ride.setSearchStartedAt(now.minusSeconds(seconds));
        return ride;
    }

    private List<NotificationRequest> notifications() {
        ArgumentCaptor<NotificationRequest> sent = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms, org.mockito.Mockito.atLeast(0)).notify(sent.capture());
        return sent.getAllValues();
    }

    @Test
    void aSearchYoungerThanTheDefaultTimeoutKeepsSearching() {
        searchingFor(239);

        assertThat(service.expireDueSearches()).isZero();

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.SEARCHING);
        verify(f.publisher, never()).publish(anyString(), anyString(), anyString(), any(), any());
        assertThat(notifications()).isEmpty();
    }

    @Test
    void atTheDefaultTimeoutTheRideEndsAsNoDriverAndTheCustomerIsTold() {
        searchingFor(240);

        assertThat(service.expireDueSearches()).isEqualTo(1);

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.NO_DRIVER);
        verify(f.publisher).publish(eq(RIDE_ID), eq("NO_DRIVER"), eq("NO_DRIVER"), any(), isNull());
        verify(f.logger).log(eq(RIDE_ID), eq("no_driver_found"), eq(RideStatus.SEARCHING), eq(RideStatus.NO_DRIVER),
                eq("SYSTEM"), eq("SYSTEM"), eq(Map.of("timeoutSeconds", 240)));
        NotificationRequest push = notifications().getFirst();
        assertThat(push.getEvent()).isEqualTo("NO_DRIVER_FOUND");
        assertThat(push.getUserIds()).containsExactly(CUSTOMER_ID);
        assertThat(push.getEntityType()).isEqualTo("RIDE");
        assertThat(push.getEntityId()).isEqualTo(RIDE_ID);
        assertThat(push.getChannels()).containsExactly("FCM_PUSH", "IN_APP");
        assertThat(push.getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("searchTimeoutSeconds", "240");
    }

    @Test
    void theCitysTimeoutApplies() {
        doReturn(new RideServiceProperties.Dispatch(180)).when(f.settings).dispatch(CITY, TENANT);
        searchingFor(181);

        assertThat(service.expireDueSearches()).isEqualTo(1);

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.NO_DRIVER);
        assertThat(notifications().getFirst().getVariables()).containsEntry("searchTimeoutSeconds", "180");
    }

    @Test
    void theSweepAsksOnlyForSearchesOlderThanTheShortestAllowedTimeout() {
        service.expireDueSearches();

        verify(f.repo).findSearchesStartedBefore(eq(now.minusSeconds(180)), eq(NoDriverTimeoutConstants.SWEEP_BATCH));
    }

    @Test
    void aSecondRunDoesNothing_theSweepIsIdempotent() {
        searchingFor(300);

        service.expireDueSearches();
        service.expireDueSearches();

        verify(f.publisher, times(1)).publish(eq(RIDE_ID), eq("NO_DRIVER"), anyString(), any(), any());
        assertThat(notifications()).hasSize(1);
    }

    @Test
    void aRideADriverAcceptedJustBeforeTheLockIsLeftAlone() {
        RideRequestEntity listed = searchingFor(300);
        // The sweep listed it as SEARCHING, but under the lock the re-read finds it assigned.
        when(f.repo.findSearchesStartedBefore(any(LocalDateTime.class), anyInt())).thenReturn(List.of(listed));
        f.ride(RideStatus.DRIVER_ASSIGNED);

        assertThat(service.expireDueSearches()).isZero();

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.DRIVER_ASSIGNED);
        assertThat(notifications()).isEmpty();
    }

    @Test
    void aRideFromBeforeTheSearchStartWasStoredCountsFromItsCreation() {
        RideRequestEntity ride = searchingFor(0);
        ride.setSearchStartedAt(null);
        ride.setCreatedAt(now.minusSeconds(241));

        assertThat(service.expireDueSearches()).isEqualTo(1);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.NO_DRIVER);
    }

    @Test
    void aLockedRideIsSkippedThisRunWithoutStoppingTheSweep() {
        searchingFor(300);
        when(f.lock.withLock(eq(RIDE_ID), any())).thenThrow(new BookingException("busy"));

        assertThat(service.expireDueSearches()).isZero();
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.SEARCHING);

        // Free again: the next run ends it.
        when(f.lock.withLock(eq(RIDE_ID), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        assertThat(service.expireDueSearches()).isEqualTo(1);
    }

    @Test
    void startingASearchStampsItsStartOnTheRideClock() {
        RideRequestEntity ride = f.ride(RideStatus.CREATED);

        f.rideService.startSearch(ride);

        assertThat(f.current().getSearchStartedAt()).isEqualTo(now);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.SEARCHING);
    }
}
