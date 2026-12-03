package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.client.LocationServiceClient;
import com.rider.dispatchservice.client.NmsServiceClient;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.NearbyDriverLocation;
import com.rider.dispatchservice.client.dto.NotificationRequest;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.dto.OfferBatchResponse;
import com.rider.dispatchservice.dispatch.dto.SearchDispatchRequest;
import com.rider.dispatchservice.dispatch.model.DispatchMode;
import com.rider.dispatchservice.dispatch.model.DispatchSearchStatus;
import com.rider.dispatchservice.dispatch.repository.DispatchSearchRepository;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import com.rider.dispatchservice.shared.exception.ConflictException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Multi-round dispatch, competing-offer withdrawal, atomic acceptance and the lease-locked sweeper,
 * against real repositories on H2. Only the HTTP clients, Redis-backed services and the clock are
 * replaced.
 */
@SpringBootTest(properties = {
        "rider.outbox.enabled=false",
        "rider.dispatch.offer-sweep-initial-delay-ms=3600000"
})
class DispatchEngineIntegrationTest {

    private static final String RIDE = "ride-1";

    /** Test clock that only moves when told to. */
    static final class MutableClock extends Clock {
        private volatile Instant now = Instant.parse("2026-01-01T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        void reset() {
            now = Instant.parse("2026-01-01T10:00:00Z");
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    @Autowired private DispatchService dispatchService;
    @Autowired private OfferTimeoutService offerTimeoutService;
    @Autowired private DriverRepository driverRepository;
    @Autowired private DriverRideRequestEventRepository eventRepository;
    @Autowired private DispatchSearchRepository searchRepository;
    @Autowired private DispatchProperties properties;
    @Autowired private MutableClock clock;
    @Autowired private JdbcTemplate jdbc;

    @MockBean private LocationServiceClient locationServiceClient;
    @MockBean private RideServiceClient rideServiceClient;
    @MockBean private NmsServiceClient nmsServiceClient;
    @MockBean private DriverCacheService driverCacheService;
    @MockBean private DriverAcceptanceRateService acceptanceRateService;
    @MockBean private DriverOfferPublisher offerPublisher;

    private RideDetails ride;

    @BeforeEach
    void setUp() {
        clock.reset();
        jdbc.update("DELETE FROM driver_ride_request_events");
        jdbc.update("DELETE FROM dispatch_search");
        jdbc.update("DELETE FROM drivers");
        properties.setMode(DispatchMode.BROADCAST);
        properties.setBatchSize(3);
        properties.setMaxRounds(10);
        properties.setSearchDeadlineSeconds(420);
        properties.setOfferTtlSeconds(30);
        properties.setEmptyRoundRetrySeconds(10);
        properties.setWithdrawnNotificationEvent("");

        ride = ride(RIDE);
        when(rideServiceClient.getRide(RIDE)).thenReturn(ride);
        when(driverCacheService.findAvailable(any())).thenAnswer(call -> new java.util.HashSet<>(call.<List<String>>getArgument(0)));
    }

    @AfterEach
    void tearDown() {
        properties.setMode(DispatchMode.BROADCAST);
    }

    private RideDetails ride(String id) {
        RideDetails r = new RideDetails();
        r.setId(id);
        r.setStatus("SEARCHING");
        r.setPickupLat(12.9);
        r.setPickupLng(77.6);
        r.setVehicleType(VehicleTypeCodes.CAB_ECONOMY);
        return r;
    }

    private void drivers(int count) {
        List<NearbyDriverLocation> near = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            String id = "d" + i;
            driverRepository.save(DriverEntity.builder().id(id).name("Driver " + i)
                    .status(DriverStatus.AVAILABLE).isDriverOnline(true).build());
            near.add(location(id, i));
        }
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any())).thenReturn(near);
    }

    private NearbyDriverLocation location(String id, double distanceKm) {
        NearbyDriverLocation l = new NearbyDriverLocation();
        l.setDriverId(id);
        l.setLatitude(12.9);
        l.setLongitude(77.6);
        l.setDistanceKm(distanceKm);
        return l;
    }

    /** Same work as the scheduled sweep, without the lease lock (which holds for 2s of real time). */
    private void runSweep() {
        offerTimeoutService.expireStaleOffers();
        offerTimeoutService.advanceIdleSearches();
    }

    private DriverStatus status(String driverId) {
        return driverRepository.findById(driverId).orElseThrow().getStatus();
    }

    private long count(String rideId, RideRequestEventType type) {
        return eventRepository.findByRideIdOrderByCreatedAtAsc(rideId).stream()
                .filter(e -> e.getEventType() == type).count();
    }

    // ---- CAB-03 ----------------------------------------------------------------------------

    @Test
    void firstRoundOffersTopBatchOnly() {
        drivers(5);

        OfferBatchResponse r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        assertThat(r.getOfferedDriverIds()).containsExactly("d1", "d2", "d3");
        assertThat(r.getSearchStatus()).isEqualTo("ACTIVE");
        assertThat(status("d4")).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void nextBatchAfterExpiryExcludesAlreadyOfferedDrivers() {
        drivers(5);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        clock.advance(Duration.ofSeconds(31));
        runSweep();

        assertThat(count(RIDE, RideRequestEventType.EXPIRED)).isEqualTo(3);
        assertThat(status("d4")).isEqualTo(DriverStatus.OFFERED);
        assertThat(status("d5")).isEqualTo(DriverStatus.OFFERED);
        assertThat(status("d1")).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(5);
        assertThat(eventRepository.findByRideIdAndDriverIdOrderByCreatedAtDesc(RIDE, "d1"))
                .filteredOn(e -> e.getEventType() == RideRequestEventType.OFFERED).hasSize(1);
    }

    @Test
    void searchEndsWithNoDriverFoundWhenEveryoneWasOfferedAndExpired() {
        drivers(2);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        clock.advance(Duration.ofSeconds(31));
        runSweep();
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus())
                .isEqualTo(DispatchSearchStatus.ACTIVE);
        clock.advance(Duration.ofSeconds(450));
        runSweep();

        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus())
                .isEqualTo(DispatchSearchStatus.EXHAUSTED);
        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(2);
    }

    @Test
    void maxRoundsEndsTheSearch() {
        drivers(6);
        properties.setMode(DispatchMode.SEQUENTIAL);
        properties.setMaxRounds(2);

        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofSeconds(31));
        runSweep();
        clock.advance(Duration.ofSeconds(31));
        runSweep();

        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(2);
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus())
                .isEqualTo(DispatchSearchStatus.EXHAUSTED);
    }

    @Test
    void overallDeadlineEndsTheSearch() {
        drivers(6);
        properties.setSearchDeadlineSeconds(60);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        clock.advance(Duration.ofSeconds(90));
        runSweep();

        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus())
                .isEqualTo(DispatchSearchStatus.EXHAUSTED);
        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(3);
    }

    @Test
    void radiusWidensWhenNobodyIsCloser() {
        driverRepository.save(DriverEntity.builder().id("far").status(DriverStatus.AVAILABLE).isDriverOnline(true).build());
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), any())).thenReturn(List.of());
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), eq(10.0), any(), any()))
                .thenReturn(List.of(location("far", 8)));

        OfferBatchResponse r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        assertThat(r.getOfferedDriverIds()).containsExactly("far");
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), any());
        verify(locationServiceClient, never()).findNearbyDrivers(anyDouble(), anyDouble(), eq(20.0), any(), any());
    }

    @Test
    void sequentialModeOffersOneDriverAtATime() {
        drivers(4);
        properties.setMode(DispatchMode.SEQUENTIAL);

        OfferBatchResponse first = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofSeconds(31));
        runSweep();

        assertThat(first.getOfferedDriverIds()).containsExactly("d1");
        assertThat(status("d2")).isEqualTo(DriverStatus.OFFERED);
        assertThat(status("d3")).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void decliningDriverIsExcludedAndLastDeclineStartsNextRoundImmediately() {
        drivers(4);
        properties.setMode(DispatchMode.SEQUENTIAL);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        dispatchService.declineOffer(RIDE, "d1", "busy");

        assertThat(status("d2")).isEqualTo(DriverStatus.OFFERED);
        assertThat(status("d1")).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(eventRepository.findByRideIdAndDriverIdOrderByCreatedAtDesc(RIDE, "d1"))
                .filteredOn(e -> e.getEventType() == RideRequestEventType.OFFERED).hasSize(1);
    }

    // ---- 20-second offers, re-offer and offer-ended frames (ride flow, Nov 2026) ----------------

    @Test
    void theDefaultsGiveTwentySecondOffersAndEnoughRoundsToOutlastTheRideTimeout() {
        DispatchProperties defaults = new DispatchProperties();

        assertThat(defaults.getOfferTtlSeconds()).isEqualTo(20);
        assertThat(defaults.getMaxRounds()).isEqualTo(30);
        // At or above the longest ride.search.noDriverTimeoutSeconds (300 s): Ride decides when the search failed.
        assertThat(defaults.getSearchDeadlineSeconds()).isGreaterThanOrEqualTo(300);
    }

    @Test
    void theLiveOfferCarriesItsClosingInstant() {
        drivers(1);
        properties.setOfferTtlSeconds(20);

        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        verify(offerPublisher).rideOffered(eq(RIDE), any(), eq("d1"), eq(clock.instant().plusSeconds(20)), eq(20));
    }

    @Test
    void anUnansweredOfferExpiresAfterTwentySeconds_theDriverIsToldOnce_andTheNextDriverGetsIt() {
        drivers(3);
        properties.setMode(DispatchMode.SEQUENTIAL);
        properties.setOfferTtlSeconds(20);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        clock.advance(Duration.ofSeconds(19));
        runSweep();
        verify(offerPublisher, never()).offerExpired(any(), any());
        assertThat(status("d2")).isEqualTo(DriverStatus.AVAILABLE);

        clock.advance(Duration.ofSeconds(2));
        runSweep();
        runSweep();

        verify(offerPublisher, times(1)).offerExpired(RIDE, "d1");
        assertThat(count(RIDE, RideRequestEventType.EXPIRED)).isEqualTo(1);
        assertThat(status("d1")).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(status("d2")).isEqualTo(DriverStatus.OFFERED);
        verify(offerPublisher).rideOffered(eq(RIDE), any(), eq("d2"), any(), eq(20));
        // d1 missed it, so it is never offered this ride again.
        verify(offerPublisher, times(1)).rideOffered(eq(RIDE), any(), eq("d1"), any(), any());
    }

    @Test
    void aDeclineHandsTheRideToTheNextDriverAndTheDeclinerIsNeverAskedAgain() {
        drivers(3);
        properties.setMode(DispatchMode.SEQUENTIAL);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        dispatchService.declineOffer(RIDE, "d1", "Driver declined from popup");
        dispatchService.declineOffer(RIDE, "d2", "Request timer expired");

        assertThat(status("d3")).isEqualTo(DriverStatus.OFFERED);
        verify(offerPublisher, times(1)).rideOffered(eq(RIDE), any(), eq("d1"), any(), any());
        verify(offerPublisher, times(1)).rideOffered(eq(RIDE), any(), eq("d2"), any(), any());
        // A repeated decline (app retry) is ignored: no extra outcome, no new round.
        dispatchService.declineOffer(RIDE, "d1", "again");
        assertThat(count(RIDE, RideRequestEventType.DECLINED)).isEqualTo(2);
        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(3);
    }

    @Test
    void aRideThatEndedAsNoDriverWithdrawsEveryOpenOfferAndTellsThoseDrivers() {
        drivers(3);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        dispatchService.closeOffersForEndedRide(RIDE, "NO_DRIVER");

        assertThat(count(RIDE, RideRequestEventType.WITHDRAWN)).isEqualTo(3);
        for (String driver : List.of("d1", "d2", "d3")) {
            assertThat(status(driver)).isEqualTo(DriverStatus.AVAILABLE);
            verify(offerPublisher).rideCancelled(RIDE, driver, "NO_DRIVER");
        }
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus()).isEqualTo(DispatchSearchStatus.CANCELLED);
    }

    @Test
    void redeliveredRideCreatedDoesNotDoubleOffer() {
        drivers(5);

        OfferBatchResponse first = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        OfferBatchResponse again = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        assertThat(again.getOfferedDriverIds()).containsExactlyInAnyOrderElementsOf(first.getOfferedDriverIds());
        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(3);
        verify(nmsServiceClient, times(3)).notify(any(NotificationRequest.class));
    }

    @Test
    void noDriversAtAllKeepsSearchActiveAndRetriesLater() {
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any())).thenReturn(List.of());

        OfferBatchResponse r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        assertThat(r.getOfferedDriverIds()).isEmpty();
        assertThat(r.getSearchStatus()).isEqualTo("ACTIVE");
        verify(locationServiceClient, atLeastOnce()).findNearbyDrivers(anyDouble(), anyDouble(), eq(20.0), any(), any());
    }

    @Test
    void searchForRideNoLongerSearchingIsClosed() {
        drivers(2);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        ride.setStatus("CANCELLED");

        OfferBatchResponse r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        assertThat(r.getOfferedDriverIds()).isEmpty();
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus())
                .isEqualTo(DispatchSearchStatus.CANCELLED);
    }

    @Test
    void scheduledSweepRunsUnderALeaseLock() {
        offerTimeoutService.sweep();

        Integer locks = jdbc.queryForObject(
                "SELECT COUNT(*) FROM shedlock WHERE name = 'dispatch-offer-timeout'", Integer.class);
        assertThat(locks).isEqualTo(1);
    }

    // ---- CAB-04 / CAB-15 -------------------------------------------------------------------

    @Test
    void acceptWithdrawsOfferFromCompetingDrivers() {
        drivers(3);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        dispatchService.acceptOffer(RIDE, "d1");

        assertThat(status("d1")).isEqualTo(DriverStatus.BUSY);
        assertThat(status("d2")).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(status("d3")).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(count(RIDE, RideRequestEventType.WITHDRAWN)).isEqualTo(2);
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus()).isEqualTo(DispatchSearchStatus.ASSIGNED);
        verify(rideServiceClient, times(1)).assignDriver(eq(RIDE), eq("d1"), any());
    }

    @Test
    void withdrawnDriverCannotAcceptAndGets409() {
        drivers(2);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        dispatchService.acceptOffer(RIDE, "d1");

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d2")).isInstanceOf(ConflictException.class);
        verify(rideServiceClient, times(1)).assignDriver(eq(RIDE), any(), any());
    }

    @Test
    void withdrawnDriverDeclineIsIgnored() {
        drivers(2);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        dispatchService.acceptOffer(RIDE, "d1");

        dispatchService.declineOffer(RIDE, "d2", "late");

        assertThat(count(RIDE, RideRequestEventType.DECLINED)).isZero();
        verify(acceptanceRateService, never()).recordOutcome("d2", false);
    }

    @Test
    void withdrawalNotificationSentOnlyWhenEventConfigured() {
        properties.setWithdrawnNotificationEvent("OFFER_WITHDRAWN");
        drivers(2);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        dispatchService.acceptOffer(RIDE, "d1");

        verify(nmsServiceClient, times(1)).notify(org.mockito.ArgumentMatchers.argThat(
                (NotificationRequest n) -> "OFFER_WITHDRAWN".equals(n.getEvent())
                        && n.getUserIds().equals(List.of("d2"))));
    }

    @Test
    void acceptOfExpiredOfferGets409() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofSeconds(31));

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d1")).isInstanceOf(ConflictException.class);
        verify(rideServiceClient, never()).assignDriver(any(), any(), any());
    }

    @Test
    void acceptAfterSweeperExpiredOfferGets409() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofSeconds(31));
        offerTimeoutService.expireStaleOffers();

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d1")).isInstanceOf(ConflictException.class);
    }

    @Test
    void acceptWhenRideAlreadyAssignedGets409() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        ride.setStatus("DRIVER_ASSIGNED");

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d1")).isInstanceOf(ConflictException.class);
        assertThat(status("d1")).isEqualTo(DriverStatus.OFFERED);
    }

    @Test
    void repeatAcceptByWinnerIsHarmless() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        dispatchService.acceptOffer(RIDE, "d1");

        dispatchService.acceptOffer(RIDE, "d1");

        verify(rideServiceClient, times(1)).assignDriver(eq(RIDE), eq("d1"), any());
    }

    @Test
    void failedAssignmentRollsBackTheClaims() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        org.mockito.Mockito.doThrow(new com.rider.dispatchservice.shared.exception.BookingException("ride down"))
                .when(rideServiceClient).assignDriver(eq(RIDE), eq("d1"), any());

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d1"))
                .isInstanceOf(com.rider.dispatchservice.shared.exception.BookingException.class);

        assertThat(status("d1")).isEqualTo(DriverStatus.OFFERED);
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus()).isEqualTo(DispatchSearchStatus.ACTIVE);
    }

    @Test
    void driverCannotWinTwoRides() {
        drivers(1);
        RideDetails second = ride("ride-2");
        when(rideServiceClient.getRide("ride-2")).thenReturn(second);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        // Simulate a stray offer for a second ride reaching the same driver.
        eventRepository.save(DriverRideRequestEventEntity.builder().id(UUID.randomUUID().toString())
                .rideId("ride-2").driverId("d1").eventType(RideRequestEventType.OFFERED)
                .createdAt(LocalDateTime.now(clock)).build());

        dispatchService.acceptOffer(RIDE, "d1");

        assertThatThrownBy(() -> dispatchService.acceptOffer("ride-2", "d1")).isInstanceOf(ConflictException.class);
        verify(rideServiceClient, never()).assignDriver(eq("ride-2"), any(), any());
    }

    @Test
    void concurrentAcceptsForOneRideHaveExactlyOneWinner() throws Exception {
        drivers(3);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (String driver : List.of("d1", "d2", "d3")) {
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    dispatchService.acceptOffer(RIDE, driver);
                    return true;
                } catch (ConflictException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        int wins = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                wins++;
            }
        }
        pool.shutdown();

        assertThat(wins).isEqualTo(1);
        verify(rideServiceClient, times(1)).assignDriver(eq(RIDE), any(), any());
        assertThat(count(RIDE, RideRequestEventType.ACCEPTED)).isEqualTo(1);
    }

    @Test
    void driverIsNeverOfferedTwoRidesAtOnce() {
        drivers(1);
        when(rideServiceClient.getRide("ride-2")).thenReturn(ride("ride-2"));

        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        OfferBatchResponse second = dispatchService.searchAndOffer("ride-2", new SearchDispatchRequest());

        assertThat(second.getOfferedDriverIds()).isEmpty();
        assertThat(count("ride-2", RideRequestEventType.OFFERED)).isZero();
    }

    // ---- organizations ---------------------------------------------------------------------

    @Test
    void aRoundAsksLocationForTheCandidateLimitPlusTheDriversAlreadyOffered() {
        drivers(4);
        int limit = properties.getCandidateLimit();

        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofSeconds(31));
        runSweep();

        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), eq(limit));
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), eq(limit + 3));
    }

    /** Location answers nearest first and cuts the list at the limit it is given. */
    private void nearestFirstCutAtTheLimit(int count) {
        List<NearbyDriverLocation> near = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            driverRepository.save(DriverEntity.builder().id("d" + i).name("Driver " + i)
                    .status(DriverStatus.AVAILABLE).isDriverOnline(true).build());
            near.add(location("d" + i, i));
        }
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any()))
                .thenAnswer(call -> {
                    Integer limit = call.getArgument(4);
                    return limit == null ? near : near.subList(0, Math.min(limit, near.size()));
                });
    }

    @Test
    void aDenseAreaOfBusyDriversDoesNotHideFreeDriversBeyondTheLimit() {
        nearestFirstCutAtTheLimit(8);
        // the six nearest drivers are busy; only the two farthest are free
        org.mockito.Mockito.doAnswer(call -> {
            java.util.Set<String> free = new java.util.HashSet<>(call.<List<String>>getArgument(0));
            free.retainAll(java.util.Set.of("d7", "d8"));
            return free;
        }).when(driverCacheService).findAvailable(any());
        int configured = properties.getCandidateLimit();
        properties.setCandidateLimit(2);
        OfferBatchResponse r;
        try {
            r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        } finally {
            properties.setCandidateLimit(configured);
        }

        assertThat(r.getOfferedDriverIds()).containsExactly("d7", "d8");
        // 2 (cut, nothing free), 8 (cut, too few free), 32 (not cut): then stop
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), eq(2));
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), eq(8));
        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), eq(32));
    }

    @Test
    void whenTheLimitIsReachedButEnoughDriversAreFreeLocationIsAskedOnce() {
        nearestFirstCutAtTheLimit(6);
        int configured = properties.getCandidateLimit();
        properties.setCandidateLimit(3);
        OfferBatchResponse r;
        try {
            r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        } finally {
            properties.setCandidateLimit(configured);
        }

        assertThat(r.getOfferedDriverIds()).containsExactly("d1", "d2", "d3");
        verify(locationServiceClient, times(1)).findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any());
    }

    @Test
    void theWideningStopsAfterTheLastAllowedAsk() {
        nearestFirstCutAtTheLimit(400);
        org.mockito.Mockito.doReturn(java.util.Set.of()).when(driverCacheService).findAvailable(any());
        int configured = properties.getCandidateLimit();
        properties.setCandidateLimit(1);
        try {
            SearchDispatchRequest pinned = new SearchDispatchRequest();
            pinned.setRadiusKm(5.0);
            dispatchService.searchAndOffer(RIDE, pinned);
            // not the point of this test
        } finally {
            properties.setCandidateLimit(configured);
        }

        verify(locationServiceClient, times(DispatchConstants.CANDIDATE_LIMIT_MAX_ASKS))
                .findNearbyDrivers(anyDouble(), anyDouble(), eq(5.0), any(), any());
    }

    @Test
    void aCandidateLimitOfZeroAsksForAllDrivers() {
        drivers(1);
        int configured = properties.getCandidateLimit();
        properties.setCandidateLimit(0);
        try {
            dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        } finally {
            properties.setCandidateLimit(configured);
        }

        verify(locationServiceClient).findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), eq(null));
    }

    @Test
    void theSweepIgnoresAnOfferOlderThanItsWindow() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofMinutes(properties.getOfferSweepWindowMinutes() + 1L));

        offerTimeoutService.expireStaleOffers();

        assertThat(count(RIDE, RideRequestEventType.EXPIRED)).isZero();
        assertThat(status("d1")).isEqualTo(DriverStatus.OFFERED);
    }

    @Test
    void theSweepExpiresAnOfferAtTheEdgeOfItsWindow() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clock.advance(Duration.ofMinutes(properties.getOfferSweepWindowMinutes()));

        offerTimeoutService.expireStaleOffers();

        assertThat(count(RIDE, RideRequestEventType.EXPIRED)).isEqualTo(1);
        assertThat(status("d1")).isEqualTo(DriverStatus.AVAILABLE);
    }

    @Test
    void theSweepLeavesOffersThatWereAnswered() {
        drivers(3);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        dispatchService.declineOffer(RIDE, "d1", null);
        clock.advance(Duration.ofSeconds(31));

        offerTimeoutService.expireStaleOffers();

        assertThat(count(RIDE, RideRequestEventType.DECLINED)).isEqualTo(1);
        assertThat(count(RIDE, RideRequestEventType.EXPIRED)).isEqualTo(2);
    }

    @Test
    void aSearchWithAnOpenOfferIsNotPickedUpBySweepAtAll() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clearInvocations(rideServiceClient);

        offerTimeoutService.advanceIdleSearches();

        verify(rideServiceClient, never()).getRide(any());
    }

    @Test
    void aSearchWaitingOutItsRetryDelayIsNotPickedUpBySweepUntilItIsDue() {
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any())).thenReturn(List.of());
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clearInvocations(rideServiceClient);

        offerTimeoutService.advanceIdleSearches();
        verify(rideServiceClient, never()).getRide(any());

        clock.advance(Duration.ofSeconds(properties.getEmptyRoundRetrySeconds()));
        offerTimeoutService.advanceIdleSearches();
        verify(rideServiceClient).getRide(RIDE);
    }

    @Test
    void aSearchIsDueOnceItsOffersHaveLapsedEvenBeforeTheyAreMarkedExpired() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clearInvocations(rideServiceClient);
        clock.advance(Duration.ofSeconds(31));

        offerTimeoutService.advanceIdleSearches();

        verify(rideServiceClient).getRide(RIDE);
    }

    @Test
    void acceptReadsTheRideBeforeAnyTransactionOpens() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        List<Boolean> inTransaction = new ArrayList<>();
        when(rideServiceClient.getRide(RIDE)).thenAnswer(call -> {
            inTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
            return ride;
        });

        dispatchService.acceptOffer(RIDE, "d1");

        assertThat(inTransaction).containsExactly(false);
        assertThat(status("d1")).isEqualTo(DriverStatus.BUSY);
    }

    @Test
    void anAcceptThatFailsAtRideStillRollsEverythingBack() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        org.mockito.Mockito.doThrow(new IllegalStateException("ride refused"))
                .when(rideServiceClient).assignDriver(eq(RIDE), eq("d1"), any());

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d1")).isInstanceOf(IllegalStateException.class);

        assertThat(status("d1")).isEqualTo(DriverStatus.OFFERED);
        assertThat(count(RIDE, RideRequestEventType.ACCEPTED)).isZero();
        assertThat(searchRepository.findById(RIDE).orElseThrow().getStatus()).isEqualTo(DispatchSearchStatus.ACTIVE);
    }

    @Test
    void aRepeatedAcceptNeverAsksRide() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        dispatchService.acceptOffer(RIDE, "d1");
        clearInvocations(rideServiceClient);

        dispatchService.acceptOffer(RIDE, "d1");

        verify(rideServiceClient, never()).getRide(any());
    }

    @Test
    void aRefusedAcceptNeverAsksRide() {
        drivers(1);
        dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());
        clearInvocations(rideServiceClient);

        assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "never-offered"))
                .isInstanceOf(com.rider.dispatchservice.shared.exception.BookingException.class);

        verify(rideServiceClient, never()).getRide(any());
    }

    private void driversOfOrganizations(String... tenants) {
        List<NearbyDriverLocation> near = new ArrayList<>();
        java.util.Map<String, DriverEntity> cached = new java.util.HashMap<>();
        for (int i = 0; i < tenants.length; i++) {
            String id = "d" + (i + 1);
            DriverEntity driver = driverRepository.save(DriverEntity.builder().id(id).name("Driver " + id)
                    .status(DriverStatus.AVAILABLE).isDriverOnline(true).tenantId(tenants[i]).build());
            cached.put(id, driver);
            near.add(location(id, i + 1));
        }
        when(driverCacheService.findAllById(any())).thenReturn(cached);
        when(locationServiceClient.findNearbyDrivers(anyDouble(), anyDouble(), anyDouble(), any(), any())).thenReturn(near);
    }

    @Test
    void aRideIsNeverOfferedToADriverOfAnotherOrganization() {
        driversOfOrganizations("org-a", "org-b", null);
        SearchDispatchRequest request = new SearchDispatchRequest();
        request.setTenantId("org-a");

        OfferBatchResponse r = dispatchService.searchAndOffer(RIDE, request);

        assertThat(r.getOfferedDriverIds()).containsExactly("d1", "d3");
        assertThat(status("d2")).isEqualTo(DriverStatus.AVAILABLE);
        assertThat(searchRepository.findById(RIDE).orElseThrow().getTenantId()).isEqualTo("org-a");
        assertThat(eventRepository.findByRideIdOrderByCreatedAtAsc(RIDE))
                .isNotEmpty().allMatch(e -> "org-a".equals(e.getTenantId()));
    }

    @Test
    void aRideWithNoOrganizationIsOfferedToDriversOfAnyOrganization() {
        driversOfOrganizations("org-a", "org-b", null);

        OfferBatchResponse r = dispatchService.searchAndOffer(RIDE, new SearchDispatchRequest());

        assertThat(r.getOfferedDriverIds()).containsExactly("d1", "d2", "d3");
        assertThat(searchRepository.findById(RIDE).orElseThrow().getTenantId()).isNull();
    }

    @Test
    void theCallersOrganizationIsStampedAndWinsOverTheRequest() {
        driversOfOrganizations("org-a");
        SearchDispatchRequest request = new SearchDispatchRequest();
        request.setTenantId("org-b");
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        new com.rider.dispatchservice.security.AuthPrincipal("internal-service", "SERVICE", "org-a"),
                        null, List.of()));
        try {
            dispatchService.searchAndOffer(RIDE, request);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }

        assertThat(searchRepository.findById(RIDE).orElseThrow().getTenantId()).isEqualTo("org-a");
    }

    @Test
    void anotherOrganizationCannotAcceptOrSeeTheOffer() {
        driversOfOrganizations("org-a");
        SearchDispatchRequest request = new SearchDispatchRequest();
        request.setTenantId("org-a");
        dispatchService.searchAndOffer(RIDE, request);

        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        new com.rider.dispatchservice.security.AuthPrincipal("d1", "DRIVER", "org-b"), null, List.of()));
        try {
            assertThatThrownBy(() -> dispatchService.acceptOffer(RIDE, "d1"))
                    .isInstanceOf(com.rider.dispatchservice.shared.exception.BookingException.class);
            assertThat(eventRepository.findByRideIdOrderByCreatedAtAsc(RIDE)).isEmpty();
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertThat(count(RIDE, RideRequestEventType.OFFERED)).isEqualTo(1);
    }
}
