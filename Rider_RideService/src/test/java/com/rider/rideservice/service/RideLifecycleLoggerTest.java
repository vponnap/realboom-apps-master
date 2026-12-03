package com.rider.rideservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.entity.RideLifecycleEntryEntity;
import com.rider.rideservice.events.RideLifecycleEvent;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideLifecycleEntryRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideLifecycleLoggerTest {

    private final RideLifecycleEntryRepository repository = mock(RideLifecycleEntryRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final RideLifecycleLogger logger = new RideLifecycleLogger(repository, new ObjectMapper(), publisher);

    private LocalDateTime logAfterEntryAt(LocalDateTime previous) {
        RideLifecycleEntryEntity prev = RideLifecycleEntryEntity.builder().id("p").rideId("r1")
                .eventName("ride_scheduled").occurredAt(previous).build();
        when(repository.findLatestByRideId(anyString())).thenReturn(Optional.of(prev));

        logger.log("r1", "scheduled_activated", RideStatus.SEARCHING, RideStatus.SEARCHING, "a", "SYSTEM", Map.of());

        ArgumentCaptor<RideLifecycleEntryEntity> saved = ArgumentCaptor.forClass(RideLifecycleEntryEntity.class);
        verify(repository).save(saved.capture());
        return saved.getValue().getOccurredAt();
    }

    @Test
    void anEventLoggedInTheSameTickAsThePreviousOne_isStillStrictlyLater() {
        LocalDateTime previous = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS).plusSeconds(5);

        assertThat(logAfterEntryAt(previous)).isEqualTo(previous.plus(1, ChronoUnit.MICROS));
    }

    @Test
    void anEventLoggedLongAfterThePreviousOne_keepsItsOwnTime() {
        LocalDateTime previous = LocalDateTime.now().minusMinutes(1);

        LocalDateTime logged = logAfterEntryAt(previous);

        assertThat(logged).isAfter(previous.plusSeconds(30));
        assertThat(logged.getNano() % 1000).isZero(); // microsecond precision, matches the column
    }

    private String loggedTenant() {
        ArgumentCaptor<RideLifecycleEntryEntity> saved = ArgumentCaptor.forClass(RideLifecycleEntryEntity.class);
        verify(repository).save(saved.capture());
        return saved.getValue().getTenantId();
    }

    @Test
    void anEntryIsStampedWithTheCallersOrganization() {
        when(repository.findLatestByRideId(anyString())).thenReturn(Optional.empty());
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        new com.rider.rideservice.security.AuthPrincipal("u", "CUSTOMER", "org-a"), null, List.of()));
        try {
            logger.log("r1", "ride_created", null, RideStatus.CREATED, "u", "USER", null);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }

        assertThat(loggedTenant()).isEqualTo("org-a");
    }

    @Test
    void aBackgroundEntryContinuesTheOrganizationOfTheRidesEarlierEntries() {
        RideLifecycleEntryEntity latest = RideLifecycleEntryEntity.builder().id("p").rideId("r1")
                .eventName("ride_created").occurredAt(LocalDateTime.now().minusMinutes(1)).tenantId("org-a").build();
        when(repository.findLatestByRideId(anyString())).thenReturn(Optional.of(latest));

        logger.log("r1", "search_expired", RideStatus.SEARCHING, RideStatus.NO_DRIVER, "SYSTEM", "SYSTEM", null);

        assertThat(loggedTenant()).isEqualTo("org-a");
    }

    private RideLifecycleEvent publishedEvent() {
        ArgumentCaptor<RideLifecycleEvent> event = ArgumentCaptor.forClass(RideLifecycleEvent.class);
        verify(publisher).publishEvent(event.capture());
        return event.getValue();
    }

    @Test
    void onlyTheLatestEntryIsRead() {
        when(repository.findLatestByRideId(anyString())).thenReturn(Optional.empty());

        logger.log("r1", "ride_created", null, RideStatus.CREATED, "u", "USER", null);

        verify(repository, never()).findByRideIdOrderByOccurredAtAsc(anyString());
    }

    @Test
    void theDriverGivenToTheLoggerIsCarriedOnThePublishedEvent() {
        when(repository.findLatestByRideId(anyString())).thenReturn(Optional.empty());

        logger.log("r1", "ride_completed", RideStatus.RIDE_STARTED, RideStatus.RIDE_COMPLETED, "d1", "DRIVER", null, "d1");

        assertThat(publishedEvent().getDriverId()).isEqualTo("d1");
    }

    @Test
    void anEventLoggedWithoutADriverSerializesWithNoDriverValue() {
        when(repository.findLatestByRideId(anyString())).thenReturn(Optional.empty());

        logger.log("r1", "no_driver_found", RideStatus.SEARCHING, RideStatus.NO_DRIVER, "SYSTEM", "SYSTEM", null);

        assertThat(publishedEvent().getDriverId()).isNull();
    }
}
