package com.rider.rideservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.PaymentServiceClient;
import com.rider.rideservice.client.dto.DirectCollectionRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DirectCollectionRecorderTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-10T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private RideRequestRepository rides;
    private PaymentServiceClient payments;
    private DirectCollectionProperties properties;
    private DirectCollectionRecorder recorder;

    @BeforeEach
    void setUp() {
        rides = mock(RideRequestRepository.class);
        payments = mock(PaymentServiceClient.class);
        properties = new DirectCollectionProperties();
        properties.setEnabled(true);
        recorder = new DirectCollectionRecorder(rides, payments, properties, CLOCK);
    }

    private static RideRequestEntity collected(String id, String channel, String tenant) {
        RideRequestEntity ride = RideRequestEntity.builder().id(id).customerId("c-" + id).driverId("drv-1").tenantId(tenant)
                .finalFare(new BigDecimal("150.00")).finalFareCurrency("INR").estimatedFare(new BigDecimal("140.00"))
                .paymentMethod("UPI").build();
        ride.setCollectionChannel(channel);
        return ride;
    }

    @Test
    void recordsEachDueCollectionUnderItsOwnOrganizationAndMarksIt() {
        when(rides.findCollectionsDueForPayment(NOW.minusDays(30), NOW, 50))
                .thenReturn(List.of(collected("r1", "UPI", "org-a"), collected("r2", "CASH", "org-b")));
        when(payments.recordDirectCollection(any(), any())).thenReturn(PaymentServiceClient.Outcome.RECORDED);

        assertThat(recorder.recordDue()).isEqualTo(2);

        ArgumentCaptor<DirectCollectionRequest> sent = ArgumentCaptor.forClass(DirectCollectionRequest.class);
        verify(payments).recordDirectCollection(eq("org-a"), sent.capture());
        assertThat(sent.getValue().rideId()).isEqualTo("r1");
        assertThat(sent.getValue().channel()).isEqualTo("UPI");
        assertThat(sent.getValue().customerId()).isEqualTo("c-r1");
        assertThat(sent.getValue().driverId()).isEqualTo("drv-1");
        assertThat(sent.getValue().amount().value()).isEqualByComparingTo("150.00");
        assertThat(sent.getValue().amount().code()).isEqualTo("INR");
        verify(payments).recordDirectCollection(eq("org-b"), any());
        verify(rides).markCollectionRecorded("r1", NOW);
        verify(rides).markCollectionRecorded("r2", NOW);
    }

    @Test
    void aRefusedRecordBacksOffAndTheRunGoesOn() {
        when(rides.findCollectionsDueForPayment(any(), any(), anyInt()))
                .thenReturn(List.of(collected("r1", "UPI", null), collected("r2", "CASH", "org-b")));
        when(payments.recordDirectCollection(eq(null), any())).thenReturn(PaymentServiceClient.Outcome.REFUSED);
        when(payments.recordDirectCollection(eq("org-b"), any())).thenReturn(PaymentServiceClient.Outcome.RECORDED);

        assertThat(recorder.recordDue()).isEqualTo(1);

        verify(rides).deferCollectionRecord("r1", NOW.plusMinutes(1));
        verify(rides, never()).markCollectionRecorded(eq("r1"), any());
        verify(rides).markCollectionRecorded("r2", NOW);
    }

    @Test
    void anOutageEndsTheRunAndBacksOffWithTheFailuresSoFar() {
        RideRequestEntity first = collected("r1", "UPI", "org-a");
        first.setCollectionRecordAttempts(2);
        when(rides.findCollectionsDueForPayment(any(), any(), anyInt())).thenReturn(List.of(first, collected("r2", "CASH", "org-a")));
        when(payments.recordDirectCollection(any(), any())).thenThrow(new DownstreamUnavailableException("payment-service",
                DownstreamUnavailableException.Reason.FAILED, null));

        assertThat(recorder.recordDue()).isZero();

        verify(rides).deferCollectionRecord("r1", NOW.plusMinutes(4));
        verify(payments).recordDirectCollection(any(), any());
    }

    @Test
    void anUnexpectedFailureBacksOffThatRideOnly_andAFailedBackoffNeverStopsTheRun() {
        when(rides.findCollectionsDueForPayment(any(), any(), anyInt()))
                .thenReturn(List.of(collected("r1", "UPI", "org-a"), collected("r2", "CASH", "org-a")));
        when(payments.recordDirectCollection(any(), any())).thenThrow(new IllegalStateException("boom"))
                .thenReturn(PaymentServiceClient.Outcome.RECORDED);
        doThrow(new IllegalStateException("db")).when(rides).deferCollectionRecord(eq("r1"), any());

        assertThat(recorder.recordDue()).isEqualTo(1);
        verify(rides).markCollectionRecorded("r2", NOW);
    }

    @Test
    void switchedOffItDoesNothing() {
        properties.setEnabled(false);

        assertThat(recorder.recordDue()).isZero();
        verifyNoInteractions(rides, payments);
    }

    @Test
    void theAmountFallsBackToTheEstimateAndTheConfiguredCurrency() {
        RideRequestEntity ride = RideRequestEntity.builder().id("r3").customerId("c3").driverId("drv-1")
                .estimatedFare(new BigDecimal("99.00")).build();
        ride.setCollectionChannel("CASH");

        DirectCollectionRequest request = recorder.requestOf(ride);

        assertThat(request.amount().value()).isEqualByComparingTo("99.00");
        assertThat(request.amount().code()).isEqualTo("INR");
        assertThat(request.channel()).isEqualTo("CASH");
    }
}
