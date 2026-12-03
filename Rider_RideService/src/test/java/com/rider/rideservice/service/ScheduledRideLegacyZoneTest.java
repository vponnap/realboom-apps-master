package com.rider.rideservice.service;

import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.ScheduleRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.railcab.configclient.city.CityLocator;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.serviceability.RideServiceabilityService;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.time.RideTimeProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static com.rider.rideservice.service.FareQuoterFixtures.noQuote;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Fixed-clock tests that the scheduled-ride comparisons follow railcab.time.legacy-zone, with the
 * default Asia/Kolkata and a second zone to prove the property is honoured (no Spring, no sleeps).
 */
class ScheduledRideLegacyZoneTest {

    /** 10:00Z: 15:30 in Asia/Kolkata, 05:00 in America/New_York (winter), 19:00 in Asia/Tokyo. */
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

    private final RideRequestRepository repository = mock(RideRequestRepository.class);
    private final RideService rideService = mock(RideService.class);

    private ScheduledRideService service(String zone) {
        RideSettings settings = new RideSettings(new RideServiceProperties(null, null, null,
                new RideServiceProperties.ScheduledRide(30, 30), null));
        when(repository.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        return new ScheduledRideService(repository, mock(RideStateMachine.class), mock(RideLifecycleLogger.class),
                rideService, settings, Clock.fixed(NOW, ZoneOffset.UTC), new RideTimeProperties(zone),
                mock(PlatformTransactionManager.class),
                new RideServiceabilityService((CityLocator) null, settings), noQuote());
    }

    private static ScheduleRideRequest request(LocalDateTime when) {
        return new ScheduleRideRequest("c1", 1.0, 2.0, "p", 3.0, 4.0, "d", "CAB_ECONOMY", when, "Cash", null);
    }

    @Test
    void kolkata_bookingBeforeLocalNowIsRejected_afterIsAccepted() {
        ScheduledRideService service = service("Asia/Kolkata");

        // 10:00 local is already past at 15:30 local (before the fix: accepted, treated as 10:00 UTC)
        assertThatThrownBy(() -> service.scheduleRide(request(LocalDateTime.of(2030, 1, 1, 15, 30))))
                .isInstanceOf(BookingException.class);
        assertThatThrownBy(() -> service.scheduleRide(request(LocalDateTime.of(2030, 1, 1, 10, 0))))
                .isInstanceOf(BookingException.class);

        RideRequestEntity saved = service.scheduleRide(request(LocalDateTime.of(2030, 1, 1, 15, 31)));
        assertThat(saved.getScheduledAt()).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 31));
        assertThat(saved.getCreatedAt()).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
        assertThat(saved.getStatus()).isEqualTo(RideStatus.SCHEDULED);
    }

    @Test
    void secondZone_isHonoured() {
        ScheduledRideService newYork = service("America/New_York");

        // 10:00 on the wall is in the future at 05:00 New York time, in the past for Kolkata
        RideRequestEntity saved = newYork.scheduleRide(request(LocalDateTime.of(2030, 1, 1, 10, 0)));
        assertThat(saved.getCreatedAt()).isEqualTo(LocalDateTime.of(2030, 1, 1, 5, 0));
        assertThatThrownBy(() -> newYork.scheduleRide(request(LocalDateTime.of(2030, 1, 1, 4, 59))))
                .isInstanceOf(BookingException.class);
    }

    @Test
    void activation_queriesWithLegacyZoneNow() {
        service("Asia/Kolkata").activateDueScheduledRides();
        ArgumentCaptor<LocalDateTime> now = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository).findByStatusAndScheduledAtBefore(eq(RideStatus.SCHEDULED), now.capture());
        assertThat(now.getValue()).isEqualTo(LocalDateTime.of(2030, 1, 1, 15, 30));
    }

    @Test
    void activation_secondZoneChangesTheBoundary() {
        service("Asia/Tokyo").activateDueScheduledRides();
        ArgumentCaptor<LocalDateTime> now = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository).findByStatusAndScheduledAtBefore(eq(RideStatus.SCHEDULED), now.capture());
        assertThat(now.getValue()).isEqualTo(LocalDateTime.of(2030, 1, 1, 19, 0));
    }

    @Test
    void reminder_cutoffIsLegacyNowPlusLeadMinutes_andVariableFormatIsUnchanged() {
        ScheduledRideService service = service("Asia/Kolkata");
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").customerId("c1").pickupAddress("Pickup")
                .status(RideStatus.SCHEDULED).scheduledAt(LocalDateTime.of(2030, 1, 1, 15, 45)).build();
        when(repository.findScheduledDueForReminder(any())).thenReturn(List.of(ride));
        when(repository.claimScheduledReminder(anyString(), any())).thenReturn(1);

        service.sendDueReminders();

        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository).findScheduledDueForReminder(cutoff.capture());
        assertThat(cutoff.getValue()).as("15:30 local + 30 min lead").isEqualTo(LocalDateTime.of(2030, 1, 1, 16, 0));
        verify(repository).claimScheduledReminder("r1", LocalDateTime.of(2030, 1, 1, 15, 30));
        // byte-identical NMS template variable: raw zone-less ISO text
        verify(rideService).notifyRide(ride, RideNotificationConstants.SCHEDULED_RIDE_REMINDER_EVENT,
                Map.of("scheduledAt", "2030-01-01T15:45", "pickupAddress", "Pickup"));
    }

    @Test
    void reminder_skipsARideWhoseTimeAlreadyPassedInLegacyZone() {
        ScheduledRideService service = service("Asia/Kolkata");
        // 10:15 wall time is long past at 15:30 local (it would still look "future" against UTC)
        RideRequestEntity ride = RideRequestEntity.builder().id("r2").customerId("c1")
                .status(RideStatus.SCHEDULED).scheduledAt(LocalDateTime.of(2030, 1, 1, 10, 15)).build();
        when(repository.findScheduledDueForReminder(any())).thenReturn(List.of(ride));

        service.sendDueReminders();

        verify(repository, never()).claimScheduledReminder(anyString(), any());
    }
}
