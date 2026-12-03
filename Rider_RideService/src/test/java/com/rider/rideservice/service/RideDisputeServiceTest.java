package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.dto.DisputePage;
import com.rider.rideservice.dto.ResolveDisputeRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.entity.TripHistoryEntity;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.DisputeResolution;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.websocket.RideEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Ops dispute queue: list, resolve ACCEPT / ADJUST / REFUND, validation, conflicts, audit row and push. */
class RideDisputeServiceTest {

    private TripTestFixture f;
    private RideDisputeService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        service = new RideDisputeService(f.repo, f.tripHistory, f.lock, f.logger, f.publisher, f.rideService, f.clock);
    }

    private RideRequestEntity disputed(String method, PaymentStatus payment) {
        RideRequestEntity ride = f.ride(RideStatus.PAYMENT_PENDING);
        ride.setPaymentMethod(method);
        ride.setPaymentStatus(payment);
        ride.setFinalFare(new BigDecimal("180.00"));
        ride.setDisputeStatus(DisputeStatus.OPEN);
        ride.setDisputeReason(DisputeReason.EARLY_DROP_TIMEOUT);
        ride.setDisputeOpenedAt(NOW.minusSeconds(600));
        return ride;
    }

    private static ResponseStatusException status(Throwable t) {
        assertThat(t).isInstanceOf(ResponseStatusException.class);
        return (ResponseStatusException) t;
    }

    @Test
    void listDefaultsToOpenCapsThePageAndMapsRides() {
        RideRequestEntity ride = disputed("Wallet", PaymentStatus.PENDING);
        when(f.repo.findDisputes(eq(DisputeStatus.OPEN), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(ride), inv.getArgument(1), 1));

        DisputePage page = service.list(null, -3, 500);

        assertThat(page.content()).extracting(r -> r.disputeStatus()).containsExactly("OPEN");
        assertThat(page.content().get(0).disputeReason()).isEqualTo("EARLY_DROP_TIMEOUT");
        assertThat(page.pageSize()).isEqualTo(100);
        assertThat(page.currentPage()).isZero();
        verify(f.repo).findDisputes(DisputeStatus.OPEN, PageRequest.of(0, 100));
    }

    @Test
    void listAllAndUnknownStatus() {
        when(f.repo.findDisputes(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        service.list("all", 0, 10);
        verify(f.repo).findDisputes(null, PageRequest.of(0, 10));
        assertThat(RideDisputeService.parseStatus("resolved_adjusted")).isEqualTo(DisputeStatus.RESOLVED_ADJUSTED);
        assertThat(status(catchThrowable(() -> service.list("MAYBE", 0, 10))).getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void acceptKeepsTheFare_recordsTheActor_auditsAndTellsTheCustomer() {
        disputed("Wallet", PaymentStatus.PENDING);

        RideRequestEntity out = service.resolve(RIDE_ID, new ResolveDisputeRequest("accept", null, " fare is fine "), "ops-7");

        assertThat(out.getDisputeStatus()).isEqualTo(DisputeStatus.RESOLVED_ACCEPTED);
        assertThat(out.getFinalFare()).isEqualByComparingTo("180.00");
        assertThat(out.getDisputeResolvedBy()).isEqualTo("ops-7");
        assertThat(out.getDisputeResolvedAt()).isEqualTo(NOW);
        assertThat(out.getDisputeNote()).isEqualTo("fare is fine");
        verify(f.logger).log(eq(RIDE_ID), eq("dispute_resolved"), eq(RideStatus.PAYMENT_PENDING),
                eq(RideStatus.PAYMENT_PENDING), eq("ops-7"), eq("ADMIN"),
                argThat((Map<String, Object> m) -> "ACCEPT".equals(m.get("resolution"))
                        && Boolean.FALSE.equals(m.get("fareApplied"))), eq(DRIVER_ID));
        verify(f.publisher).publish(RideEventMessage.builder().event("RIDE_DISPUTE_RESOLVED").rideId(RIDE_ID)
                .status("PAYMENT_PENDING").finalFare(Money.of(new BigDecimal("180.00"), "INR")).disputeStatus("RESOLVED_ACCEPTED")
                .resolution("ACCEPT").build());
        ArgumentCaptor<NotificationRequest> push = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms).notify(push.capture());
        assertThat(push.getValue().getEvent()).isEqualTo("RIDE_DISPUTE_RESOLVED");
        assertThat(push.getValue().getVariables()).containsEntry("resolution", "ACCEPT").containsEntry("finalFare", "180.00")
                .containsEntry("rideId", RIDE_ID);
    }

    @Test
    void adjustSetsTheNewFareBeforeSettlementAndUpdatesTripHistory() {
        disputed("Wallet", PaymentStatus.PENDING);
        TripHistoryEntity history = TripHistoryEntity.builder().id("h1").rideId(RIDE_ID).build();
        when(f.tripHistory.findByRideId(RIDE_ID)).thenReturn(Optional.of(history));

        RideRequestEntity out = service.resolve(RIDE_ID, new ResolveDisputeRequest("ADJUST", new Money("INR", new BigDecimal("120.5")), null),
                "ops-7");

        assertThat(out.getDisputeStatus()).isEqualTo(DisputeStatus.RESOLVED_ADJUSTED);
        assertThat(out.getFinalFare()).isEqualByComparingTo("120.50");
        assertThat(history.getFinalFare()).isEqualByComparingTo("120.50");
        verify(f.tripHistory).save(history);
    }

    @Test
    void refundZeroesACashOrWalletRideNotYetPaid() {
        disputed("Cash", PaymentStatus.PENDING);

        RideRequestEntity out = service.resolve(RIDE_ID, new ResolveDisputeRequest("REFUND", null, "driver left early"), "ops-7");

        assertThat(out.getDisputeStatus()).isEqualTo(DisputeStatus.RESOLVED_REFUNDED);
        assertThat(out.getFinalFare()).isEqualByComparingTo("0.00");
    }

    @Test
    void anAlreadyCapturedPaymentOnlyRecordsTheDecision() {
        disputed("UPI", PaymentStatus.COMPLETED);

        RideRequestEntity adjusted = service.resolve(RIDE_ID, new ResolveDisputeRequest("ADJUST", new Money("INR", BigDecimal.TEN), "n"), "ops-7");
        assertThat(adjusted.getFinalFare()).isEqualByComparingTo("180.00");
        assertThat(adjusted.getDisputeStatus()).isEqualTo(DisputeStatus.RESOLVED_ADJUSTED);
        verify(f.tripHistory, never()).save(any());
    }

    @Test
    void fareForCoversEveryCase() {
        RideRequestEntity gatewayUnpaid = RideRequestEntity.builder().paymentMethod("Card").paymentStatus(PaymentStatus.PENDING).build();
        assertThat(RideDisputeService.fareFor(DisputeResolution.REFUND, gatewayUnpaid, null)).isNull();
        assertThat(RideDisputeService.fareFor(DisputeResolution.ADJUST, gatewayUnpaid, new BigDecimal("5"))).isEqualByComparingTo("5.00");
        assertThat(RideDisputeService.fareFor(DisputeResolution.ACCEPT, gatewayUnpaid, BigDecimal.ONE)).isNull();
        RideRequestEntity walletPaid = RideRequestEntity.builder().paymentMethod("wallet").paymentStatus(PaymentStatus.COMPLETED).build();
        assertThat(RideDisputeService.fareFor(DisputeResolution.REFUND, walletPaid, null)).isNull();
        RideRequestEntity noMethod = RideRequestEntity.builder().paymentMethod(null).paymentStatus(PaymentStatus.PENDING).build();
        assertThat(RideDisputeService.fareFor(DisputeResolution.REFUND, noMethod, null)).isEqualByComparingTo("0.00");
    }

    @Test
    void badRequestsAreRefusedBeforeAnythingIsRead() {
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("ACCEPT", null, null), " ")))
                .getStatusCode().value()).isEqualTo(400);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("ACCEPT", null, null),
                "x".repeat(65)))).getStatusCode().value()).isEqualTo(400);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, null, "ops"))).getStatusCode().value()).isEqualTo(400);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("WAIVE", null, null), "ops")))
                .getStatusCode().value()).isEqualTo(400);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("ADJUST", null, null), "ops")))
                .getStatusCode().value()).isEqualTo(400);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID,
                new ResolveDisputeRequest("ADJUST", new Money("INR", new BigDecimal("-1")), null), "ops"))).getStatusCode().value()).isEqualTo(400);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID,
                new ResolveDisputeRequest("ACCEPT", null, "n".repeat(501)), "ops"))).getStatusCode().value()).isEqualTo(400);
        verify(f.repo, never()).findById(anyString());
    }

    @Test
    void anUnknownOrOtherOrganizationsRideIsNotFound_andNoOpenDisputeIsAConflict() {
        assertThat(status(catchThrowable(() -> service.resolve("missing", new ResolveDisputeRequest("ACCEPT", null, null), "ops")))
                .getStatusCode().value()).isEqualTo(404);

        f.ride(RideStatus.CLOSED);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("ACCEPT", null, null), "ops")))
                .getStatusCode().value()).isEqualTo(409);

        RideRequestEntity resolved = disputed("Cash", PaymentStatus.PENDING);
        resolved.setDisputeStatus(DisputeStatus.RESOLVED_ACCEPTED);
        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("REFUND", null, null), "ops")))
                .getStatusCode().value()).isEqualTo(409);
        verify(f.nms, never()).notify(any());
    }

    @Test
    void lockContentionIsAConflict() {
        disputed("Cash", PaymentStatus.PENDING);
        org.mockito.Mockito.doThrow(new BookingException("busy")).when(f.lock).withLock(anyString(), any());

        assertThat(status(catchThrowable(() -> service.resolve(RIDE_ID, new ResolveDisputeRequest("ACCEPT", null, null), "ops")))
                .getStatusCode().value()).isEqualTo(409);
    }
}
