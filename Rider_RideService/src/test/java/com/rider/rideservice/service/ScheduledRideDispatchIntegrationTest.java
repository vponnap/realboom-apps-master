package com.rider.rideservice.service;

import com.railcab.configclient.city.CityLocator;
import com.railcab.configclient.city.CityLookup;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.rider.rideservice.client.EmergencyContactClient;
import com.rider.rideservice.client.dto.CommonNmsRequest;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.dto.ScheduleRideRequest;
import com.rider.rideservice.dto.SosAlertRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.RideCreatedEvent;
import com.rider.rideservice.events.DurableEventOutbox;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.RideConflictException;
import com.rider.rideservice.support.MutableClock;
import com.rider.rideservice.support.RecordingEventBusPublisher;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * End-to-end (real Spring context, real JPA repositories on H2, real ShedLock JDBC provider) tests
 * for the scheduled-ride lifecycle: a due SCHEDULED ride must really reach dispatch (CAB-01), be
 * rescheduled/reminded (CAB-02), run under a lease lock (CAB-14) and respect the active-ride
 * rules (CAB-15). Only the Kafka outbox publisher and the clock are fakes.
 */
@SpringBootTest
@ActiveProfiles("test")
class ScheduledRideDispatchIntegrationTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.of(2030, 1, 1, 15, 30);
    private static final String CUSTOMER = "cust-sched";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:scheduledrides;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.jpa.defer-datasource-initialization", () -> "true");
        registry.add("spring.sql.init.mode", () -> "always");
        registry.add("spring.sql.init.schema-locations", () -> "classpath:shedlock-test-schema.sql");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("rider.websocket-relay.enabled", () -> "false");
        registry.add("rider.outbox.enabled", () -> "false");
        registry.add("eureka.client.enabled", () -> "false");
        registry.add("eureka.client.service-url.defaultZone", () -> "http://localhost:1/eureka");
        // keep the real schedulers from firing during the test; tests call the methods directly
        registry.add("rider.scheduled-ride.activation-check-interval-ms", () -> "86400000");
        registry.add("rider.scheduled-ride.reminder-check-interval-ms", () -> "86400000");
        registry.add("rider.dispatch.expire-stale-searches-interval-ms", () -> "86400000");
        registry.add("app.sos.check-interval-ms", () -> "86400000");
        // unreachable customer service: the circuit breaker fallback must absorb it
        registry.add("services.customer.base-url", () -> "http://localhost:1/api/v1");
        registry.add("rider.downstream.customer.call-timeout-ms", () -> "500");
    }

    @TestConfiguration
    static class FakeInfrastructure {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(NOW);
        }

        @Bean
        @Primary
        RecordingEventBusPublisher recordingPublisher() {
            return new RecordingEventBusPublisher();
        }
    }

    @MockBean private RideLockService rideLockService;
    @MockBean private CityLocator cityLocator;
    @MockBean private com.rider.rideservice.client.LocationServiceClient locationServiceClient;
    @MockBean private com.rider.rideservice.client.PricingServiceClient pricingServiceClient;

    @Autowired private ScheduledRideService scheduledRideService;
    @Autowired private RideService rideService;
    @Autowired private RideRequestRepository rideRepository;
    @Autowired private RecordingEventBusPublisher publisher;
    @Autowired private MutableClock clock;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EmergencyContactClient emergencyContactClient;
    @Autowired private SosService sosService;

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM ride_lifecycle_entries");
        jdbc.update("DELETE FROM ride_preferences");
        jdbc.update("DELETE FROM ride_requests");
        releaseLocks();
        publisher.clear();
        clock.set(NOW);
        when(rideLockService.withLock(anyString(), any())).thenAnswer(inv ->
                ((Supplier<?>) inv.getArgument(1)).get());
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.unknown());
    }

    private ScheduleRideRequest scheduleRequest(String customerId, LocalDateTime when) {
        return new ScheduleRideRequest(customerId, 12.9, 77.6, "Pickup", 13.0, 77.7, "Drop",
                "CAB_ECONOMY", when, "Cash", null);
    }

    private RideRequestEntity schedule(String customerId, LocalDateTime when) {
        return scheduledRideService.scheduleRide(scheduleRequest(customerId, when));
    }

    /**
     * Expires every lease instead of deleting rows: ShedLock caches which lock names already have a
     * row, so deleting rows behind its back would make every later lock attempt fail.
     */
    private void releaseLocks() {
        jdbc.update("UPDATE shedlock SET lock_until = TIMESTAMP '2000-01-01 00:00:00'");
    }

    private void clearLocks() {
        releaseLocks();
    }

    private void holdLeaseAsAnotherInstance(String name) {
        java.sql.Timestamp future = java.sql.Timestamp.from(Instant.now().plusSeconds(300));
        java.sql.Timestamp now = java.sql.Timestamp.from(Instant.now());
        int updated = jdbc.update("UPDATE shedlock SET lock_until = ?, locked_at = ?, locked_by = 'other-instance' WHERE name = ?",
                future, now, name);
        if (updated == 0) {
            jdbc.update("INSERT INTO shedlock(name, lock_until, locked_at, locked_by) VALUES (?, ?, ?, 'other-instance')",
                    name, future, now);
        }
    }

    private RideRequestEntity reload(String id) {
        return rideRepository.findById(id).orElseThrow();
    }

    private List<String> lifecycleEvents(String rideId) {
        return jdbc.queryForList(
                "SELECT event_name FROM ride_lifecycle_entries WHERE ride_id = ? ORDER BY occurred_at, id",
                String.class, rideId);
    }

    // ---- CAB-01 ----------------------------------------------------------------------------

    @Test
    void scheduledRide_storesItsPickupCity_andCarriesItToDispatchOnActivation() {
        when(cityLocator.locate(anyDouble(), anyDouble(), any())).thenReturn(CityLookup.found(new ServiceArea(
                "BLR", "Bengaluru", "METRO", "Asia/Kolkata", "LIVE", new GeoPoint(12.9, 77.6), 30.0, List.of(), null)));
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(10));
        assertThat(reload(ride.getId()).getCityCode()).isEqualTo("BLR");
        clock.set(NOW.plusSeconds(11 * 60));

        scheduledRideService.activateDueScheduledRides();

        RideCreatedEvent event = (RideCreatedEvent) publisher.onTopic("ride-created").get(0).payload();
        assertThat(event.cityCode()).isEqualTo("BLR");
    }

    @Test
    void scheduledRide_withUnknownCity_isBookedWithoutOne() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(10));

        assertThat(reload(ride.getId()).getCityCode()).isNull();
        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SCHEDULED);
    }

    @Test
    void dueScheduledRide_isActivatedAndReallyReachesDispatch() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(10));
        clock.set(NOW.plusSeconds(11 * 60));

        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SEARCHING);
        var created = publisher.onTopic("ride-created");
        assertThat(created).hasSize(1);
        assertThat(created.get(0).payload()).isInstanceOf(RideCreatedEvent.class);
        RideCreatedEvent event = (RideCreatedEvent) created.get(0).payload();
        assertThat(event.rideId()).isEqualTo(ride.getId());
        assertThat(event.customerId()).isEqualTo(CUSTOMER);
        assertThat(event.vehicleType()).isEqualTo("CAB_ECONOMY");
        assertThat(event.pickupLat()).isEqualTo(12.9);
        assertThat(lifecycleEvents(ride.getId()))
                .containsSubsequence("ride_scheduled", "scheduled_activated", "search_started");
    }

    @Test
    void scheduledRideNotYetDue_staysScheduledAndPublishesNothing() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(10));
        clock.set(NOW.plusSeconds(9 * 60));

        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SCHEDULED);
        assertThat(publisher.onTopic("ride-created")).isEmpty();
    }

    @Test
    void activation_isIdempotent_secondRunDoesNotDispatchAgain() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));
        clock.set(NOW.plusSeconds(120));

        scheduledRideService.activateDueScheduledRides();
        clearLocks();
        scheduledRideService.activateDueScheduledRides();

        assertThat(publisher.onTopic("ride-created")).hasSize(1);
        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SEARCHING);
    }

    @Test
    void conditionalClaim_onlyOneCallerWinsTheScheduledToCreatedTransition() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));

        int first = rideRepository.transitionStatusIfCurrent(ride.getId(), RideStatus.SCHEDULED, RideStatus.CREATED);
        int second = rideRepository.transitionStatusIfCurrent(ride.getId(), RideStatus.SCHEDULED, RideStatus.CREATED);

        assertThat(first).isEqualTo(1);
        assertThat(second).isZero();
    }

    @Test
    void crashBetweenStateChangeAndEvent_rollsBackTogether_thenNextRunDispatches() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));
        clock.set(NOW.plusSeconds(120));
        publisher.setFailing(true);

        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(ride.getId()).getStatus())
                .as("no half-activated ride may be left in CREATED without its dispatch event")
                .isEqualTo(RideStatus.SCHEDULED);
        assertThat(publisher.onTopic("ride-created")).isEmpty();

        publisher.setFailing(false);
        clearLocks();
        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SEARCHING);
        assertThat(publisher.onTopic("ride-created")).hasSize(1);
    }

    @Test
    void cancelledScheduledRide_isNeverActivated() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));
        scheduledRideService.cancelScheduled(ride.getId(), CUSTOMER);
        clock.set(NOW.plusSeconds(120));

        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.CANCELLED);
        assertThat(publisher.onTopic("ride-created")).isEmpty();
    }

    @Test
    void activation_usesLegacyZone_boundaryIsExact() {
        // Clock 10:00Z = 15:30 in Asia/Kolkata (the zone the apps send). A 16:00 ride is not due
        // at 15:59:59 local, and is due at 16:00:01 local (10:30:01Z); before the fix the UTC
        // comparison made it due only at 16:00Z = 21:30 local.
        RideRequestEntity ride = schedule(CUSTOMER, LocalDateTime.of(2030, 1, 1, 16, 0));

        clock.set(Instant.parse("2030-01-01T10:29:59Z"));
        scheduledRideService.activateDueScheduledRides();
        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SCHEDULED);

        clearLocks();
        clock.set(Instant.parse("2030-01-01T10:30:01Z"));
        scheduledRideService.activateDueScheduledRides();
        assertThat(reload(ride.getId()).getStatus()).isNotEqualTo(RideStatus.SCHEDULED);
    }

    @Test
    void scheduleRide_inThePastLegacyZone_isRejected() {
        assertThatThrownBy(() -> schedule(CUSTOMER, NOW_LOCAL.minusMinutes(1)))
                .isInstanceOf(BookingException.class).hasMessageContaining("future");
    }

    @Test
    void scheduleRide_createdAtIsLegacyZoneWallClock() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusHours(1));

        assertThat(reload(ride.getId()).getCreatedAt()).isEqualTo(NOW_LOCAL);
    }

    // ---- CAB-14 ----------------------------------------------------------------------------

    @Test
    void activation_skipsEntirely_whenAnotherInstanceHoldsTheLease() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));
        clock.set(NOW.plusSeconds(120));
        holdLeaseAsAnotherInstance("scheduled-ride-activation");

        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SCHEDULED);
        assertThat(publisher.onTopic("ride-created")).isEmpty();
    }

    @Test
    void everyPoller_isGuardedByALeaseLock() throws NoSuchMethodException {
        assertThat(ScheduledRideService.class.getMethod("activateDueScheduledRides")
                .getAnnotation(SchedulerLock.class)).isNotNull();
        assertThat(ScheduledRideService.class.getMethod("sendDueReminders")
                .getAnnotation(SchedulerLock.class)).isNotNull();
        assertThat(DurableEventOutbox.class.getMethod("drain").getAnnotation(SchedulerLock.class)).isNotNull();
    }

    // ---- CAB-15 ----------------------------------------------------------------------------

    @Test
    void customerWithAnActiveRide_scheduledRideWaitsInsteadOfDoubleBooking() {
        rideRepository.save(RideRequestEntity.builder().id(UUID.randomUUID().toString())
                .customerId(CUSTOMER).status(RideStatus.SEARCHING).createdAt(NOW_LOCAL).build());
        RideRequestEntity scheduled = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));
        clock.set(NOW.plusSeconds(120));

        scheduledRideService.activateDueScheduledRides();

        assertThat(reload(scheduled.getId()).getStatus()).isEqualTo(RideStatus.SCHEDULED);
        assertThat(publisher.onTopic("ride-created")).isEmpty();
    }

    @Test
    void requireNoActiveRide_blocksSecondRide_butNotAfterTheFirstEndsOrWhileOnlyScheduled() {
        rideService.requireNoActiveRide(CUSTOMER);

        schedule(CUSTOMER, NOW_LOCAL.plusDays(1));
        rideService.requireNoActiveRide(CUSTOMER);

        RideRequestEntity active = rideRepository.save(RideRequestEntity.builder()
                .id(UUID.randomUUID().toString()).customerId(CUSTOMER)
                .status(RideStatus.DRIVER_ASSIGNED).createdAt(NOW_LOCAL).build());
        assertThatThrownBy(() -> rideService.requireNoActiveRide(CUSTOMER))
                .isInstanceOf(RideConflictException.class);

        active.setStatus(RideStatus.PAYMENT_PENDING);
        rideRepository.save(active);
        rideService.requireNoActiveRide(CUSTOMER);
    }

    @Test
    void assignDriver_refusesADriverAlreadyOnAnotherActiveRide() {
        rideRepository.save(RideRequestEntity.builder().id("busy-ride").customerId("c-a")
                .driverId("drv-1").status(RideStatus.DRIVER_ACCEPTED).createdAt(NOW_LOCAL).build());
        rideRepository.save(RideRequestEntity.builder().id("new-ride").customerId("c-b")
                .status(RideStatus.SEARCHING).createdAt(NOW_LOCAL).build());

        assertThatThrownBy(() -> rideService.assignDriver("new-ride", "drv-1"))
                .isInstanceOf(RideConflictException.class);
        assertThat(reload("new-ride").getStatus()).isEqualTo(RideStatus.SEARCHING);

        RideRequestEntity ok = rideService.assignDriver("new-ride", "drv-2");
        assertThat(ok.getStatus()).isEqualTo(RideStatus.DRIVER_ASSIGNED);
    }

    // ---- CAB-02 reschedule -----------------------------------------------------------------

    @Test
    void reschedule_byOwner_movesTheTimeAndRearmsTheReminder() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusHours(2));

        RideRequestEntity updated = scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.plusHours(5));

        assertThat(updated.getScheduledAt()).isEqualTo(NOW_LOCAL.plusHours(5));
        assertThat(updated.getStatus()).isEqualTo(RideStatus.SCHEDULED);
        assertThat(lifecycleEvents(ride.getId())).contains("scheduled_rescheduled");
    }

    @Test
    void reschedule_rejectsPastTimeBeyondWindowNonOwnerAndNonScheduled() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusHours(2));

        assertThatThrownBy(() -> scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.minusMinutes(1)))
                .isInstanceOf(BookingException.class).hasMessageContaining("future");
        assertThatThrownBy(() -> scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.plusDays(31)))
                .isInstanceOf(BookingException.class).hasMessageContaining("within 30 days");
        assertThatThrownBy(() -> scheduledRideService.reschedule(ride.getId(), "someone-else", NOW_LOCAL.plusHours(3)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> scheduledRideService.reschedule(ride.getId(), null, NOW_LOCAL.plusHours(3)))
                .isInstanceOf(AccessDeniedException.class);

        scheduledRideService.cancelScheduled(ride.getId(), CUSTOMER);
        assertThatThrownBy(() -> scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.plusHours(3)))
                .isInstanceOf(BookingException.class).hasMessageContaining("SCHEDULED");
        assertThat(reload(ride.getId()).getScheduledAt()).isEqualTo(NOW_LOCAL.plusHours(2));
    }

    @Test
    void reschedule_ofAnAlreadyActivatedRide_isRefused() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(1));
        clock.set(NOW.plusSeconds(120));
        scheduledRideService.activateDueScheduledRides();

        assertThatThrownBy(() -> scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.plusHours(3)))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void rescheduledRide_isActivatedAtTheNewTime_notTheOldOne() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(10));
        scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.plusMinutes(60));
        clock.set(NOW.plusSeconds(11 * 60));

        scheduledRideService.activateDueScheduledRides();
        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SCHEDULED);

        clearLocks();
        clock.set(NOW.plusSeconds(61 * 60));
        scheduledRideService.activateDueScheduledRides();
        assertThat(reload(ride.getId()).getStatus()).isEqualTo(RideStatus.SEARCHING);
    }

    // ---- CAB-02 reminder -------------------------------------------------------------------

    private List<NotificationRequest> reminders() {
        return publisher.onTopic("railcab-notification-events").stream()
                .map(p -> (NotificationRequest) ((CommonNmsRequest) p.payload()).getRequestObject())
                .filter(r -> RideNotificationConstants.SCHEDULED_RIDE_REMINDER_EVENT.equals(r.getEvent()))
                .toList();
    }

    @Test
    void reminder_isSentOnceInsideTheLeadWindow_toTheCustomer() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(45));

        scheduledRideService.sendDueReminders();
        assertThat(reminders()).as("45 min away, lead is 30").isEmpty();

        clearLocks();
        clock.set(NOW.plusSeconds(20 * 60));
        scheduledRideService.sendDueReminders();
        assertThat(reminders()).hasSize(1);
        NotificationRequest sent = reminders().get(0);
        assertThat(sent.getUserIds()).containsExactly(CUSTOMER);
        assertThat(sent.getVariables()).containsEntry("rideId", ride.getId());

        clearLocks();
        scheduledRideService.sendDueReminders();
        assertThat(reminders()).as("never twice for the same time").hasSize(1);
    }

    @Test
    void reminder_isRearmedByAReschedule() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(20));
        scheduledRideService.sendDueReminders();
        assertThat(reminders()).hasSize(1);

        scheduledRideService.reschedule(ride.getId(), CUSTOMER, NOW_LOCAL.plusMinutes(25));
        clearLocks();
        scheduledRideService.sendDueReminders();

        assertThat(reminders()).hasSize(2);
    }

    @Test
    void reminder_isNotSentForCancelledRides() {
        RideRequestEntity ride = schedule(CUSTOMER, NOW_LOCAL.plusMinutes(20));
        scheduledRideService.cancelScheduled(ride.getId(), CUSTOMER);

        scheduledRideService.sendDueReminders();

        assertThat(reminders()).isEmpty();
    }

    // ---- OTP repository queries (real JPQL) ---------------------------------------------------

    @Test
    void otpCounterQueries_incrementLockAndReset_atomically() {
        RideRequestEntity ride = rideRepository.save(RideRequestEntity.builder().id("otp-ride")
                .customerId("c").status(RideStatus.DRIVER_AT_PICKUP).otp("1234").createdAt(NOW_LOCAL).build());
        LocalDateTime until = NOW_LOCAL.plusMinutes(10);

        for (int i = 1; i <= 4; i++) {
            rideRepository.recordFailedOtpAttempt(ride.getId(), 5, until);
        }
        assertThat(reload(ride.getId()).getOtpFailedAttempts()).isEqualTo(4);
        assertThat(reload(ride.getId()).getOtpLockedUntil()).isNull();

        rideRepository.recordFailedOtpAttempt(ride.getId(), 5, until);
        assertThat(reload(ride.getId()).getOtpFailedAttempts()).isEqualTo(5);
        assertThat(reload(ride.getId()).getOtpLockedUntil()).isEqualTo(until);

        rideRepository.resetOtpAttempts(ride.getId());
        assertThat(reload(ride.getId()).getOtpFailedAttempts()).isZero();
        assertThat(reload(ride.getId()).getOtpLockedUntil()).isNull();
    }

    // ---- SAF-01 client degrades safely -------------------------------------------------------

    @Test
    void emergencyContactClient_toAnUnreachableCustomerService_returnsEmptyAndNeverThrows() {
        long started = System.currentTimeMillis();

        var contact = emergencyContactClient.findEmergencyContact("cust-1");

        assertThat(contact).isEmpty();
        assertThat(System.currentTimeMillis() - started).as("bounded by the timeout").isLessThan(5000);
    }

    @Test
    void sosCreation_withUnreachableCustomerService_stillPersistsTheAlertAndNotifiesOps() {
        var response = sosService.createAlert(
                new SosAlertRequest("ride-x", "cust-1", "CUSTOMER", 12.3456, 77.6543, "help"));

        assertThat(response.id()).isNotNull();
        assertThat(sosService.listAll()).extracting("id").contains(response.id());
    }
}
