package com.rider.customerservice.rating.customerrating.application;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.customerservice.rating.customerrating.domain.CustomerRating;
import com.rider.customerservice.rating.customerrating.domain.CustomerRatingRepository;
import com.rider.customerservice.rating.customerrating.domain.DuplicateCustomerRatingException;
import com.rider.customerservice.rating.customerrating.domain.RatedRide;
import com.rider.customerservice.rating.customerrating.domain.RideLookup;
import com.rider.customerservice.shared.exception.ConflictException;
import com.rider.customerservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CustomerRatingServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-08T10:00:00Z");

    private CustomerRatingRepository repository;
    private RideLookup rideLookup;
    private CustomerRatingService service;

    @BeforeEach
    void setUp() {
        repository = mock(CustomerRatingRepository.class);
        rideLookup = mock(RideLookup.class);
        service = new CustomerRatingService(repository, rideLookup, Clock.fixed(NOW, ZoneOffset.UTC));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static SubmitCustomerRatingCommand byDriver(String driverId, int rating, String comment) {
        return new SubmitCustomerRatingCommand("r1", driverId, true, "org-a", "Bearer t", rating, comment);
    }

    private void ride(String driverId, String status) {
        when(rideLookup.find("r1", "Bearer t")).thenReturn(Optional.of(new RatedRide("r1", "cust-1", driverId, status)));
    }

    @Test
    void theRidesDriverRatesTheCustomerTakenFromTheRide() {
        ride("drv-1", "CLOSED");

        CustomerRatingView view = service.submit(byDriver("drv-1", 4, "  polite rider "));

        assertThat(view.rideId()).isEqualTo("r1");
        assertThat(view.customerId()).isEqualTo("cust-1");
        assertThat(view.driverId()).isEqualTo("drv-1");
        assertThat(view.rating()).isEqualTo(4);
        assertThat(view.comment()).isEqualTo("polite rider");
        assertThat(view.createdAt()).isEqualTo(NOW);
        assertThat(view.id()).isNotBlank();
        ArgumentCaptor<CustomerRating> saved = ArgumentCaptor.forClass(CustomerRating.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().tenantId()).isEqualTo("org-a");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "CLOSED", "PAYMENT_FAILED"})
    void everyFinishedStatusIsRatable_includingCashWaitingForConfirmation(String status) {
        ride("drv-1", status);

        assertThat(service.submit(byDriver("drv-1", 5, null)).comment()).isNull();
    }

    @Test
    void notTheRidesDriver_is403AndNothingIsStored() {
        ride("drv-2", "CLOSED");

        assertThatThrownBy(() -> service.submit(byDriver("drv-1", 4, null)))
                .isInstanceOf(AccessDeniedException.class).hasMessageContaining("ride you drove");
        verify(repository, never()).save(any());
    }

    @Test
    void aNonDriverCaller_is403WithoutAskingRide() {
        SubmitCustomerRatingCommand customer = new SubmitCustomerRatingCommand("r1", "cust-1", false, "org-a",
                "Bearer t", 4, null);

        assertThatThrownBy(() -> service.submit(customer)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(rideLookup, repository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SEARCHING", "DRIVER_ACCEPTED", "RIDE_STARTED", "EARLY_DROP_REQUESTED", "CANCELLED"})
    void rideNotFinished_is409(String status) {
        ride("drv-1", status);

        assertThatThrownBy(() -> service.submit(byDriver("drv-1", 4, null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("completed");
        verify(repository, never()).save(any());
    }

    @Test
    void alreadyRated_is409ByThePreCheck() {
        ride("drv-1", "CLOSED");
        when(repository.existsForRide("r1")).thenReturn(true);

        assertThatThrownBy(() -> service.submit(byDriver("drv-1", 4, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("You have already rated this rider for this ride.");
        verify(repository, never()).save(any());
    }

    @Test
    void aConcurrentDoubleSubmit_caughtByTheUniqueConstraint_is409() {
        ride("drv-1", "CLOSED");
        when(repository.save(any())).thenThrow(new DuplicateCustomerRatingException("r1"));

        assertThatThrownBy(() -> service.submit(byDriver("drv-1", 4, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("You have already rated this rider for this ride.");
    }

    @Test
    void unknownRide_is404() {
        when(rideLookup.find("r1", "Bearer t")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(byDriver("drv-1", 4, null))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void rideServiceDown_isNeverASilentSuccess() {
        when(rideLookup.find("r1", "Bearer t")).thenThrow(new DownstreamUnavailableException("ride-service",
                DownstreamUnavailableException.Reason.FAILED, null));

        assertThatThrownBy(() -> service.submit(byDriver("drv-1", 4, null)))
                .isInstanceOf(DownstreamUnavailableException.class);
        verify(repository, never()).save(any());
    }
}
