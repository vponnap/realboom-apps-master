package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.DisputeReason;
import com.rider.rideservice.model.DisputeStatus;
import com.rider.rideservice.model.RideStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Opening a dispute keeps the first one, and only an OPEN dispute is announced. */
class RideDisputesTest {

    private static final Instant AT = Instant.parse("2026-11-08T10:00:00Z");

    @Test
    void openSetsTheDisputeOnceAndKeepsAnExistingOne() {
        RideRequestEntity ride = RideRequestEntity.builder().build();
        RideDisputes.open(ride, DisputeReason.EARLY_DROP_TIMEOUT, AT);
        RideDisputes.open(ride, DisputeReason.COMPLETED_WITH_OVERRIDE, AT.plusSeconds(5));

        assertThat(ride.getDisputeStatus()).isEqualTo(DisputeStatus.OPEN);
        assertThat(ride.getDisputeReason()).isEqualTo(DisputeReason.EARLY_DROP_TIMEOUT);
        assertThat(ride.getDisputeOpenedAt()).isEqualTo(AT);
    }

    @Test
    void onlyAnOpenDisputeWithAReasonIsAnnounced() {
        TripTestFixture f = new TripTestFixture();
        RideDisputes disputes = new RideDisputes(f.rideService, f.publisher);

        disputes.notifyOpened(null);
        disputes.notifyOpened(RideRequestEntity.builder().id("r").customerId("c").build());
        disputes.notifyOpened(RideRequestEntity.builder().id("r").customerId("c")
                .disputeStatus(DisputeStatus.RESOLVED_ACCEPTED).disputeReason(DisputeReason.EARLY_DROP_TIMEOUT).build());
        disputes.notifyOpened(RideRequestEntity.builder().id("r").customerId("c").disputeStatus(DisputeStatus.OPEN).build());
        verify(f.nms, never()).notify(any());
        verify(f.publisher, never()).publish(any(com.rider.rideservice.websocket.RideEventMessage.class));

        disputes.notifyOpened(RideRequestEntity.builder().id("r").customerId("c").disputeStatus(DisputeStatus.OPEN)
                .disputeReason(DisputeReason.COMPLETED_WITH_OVERRIDE).build());
        verify(f.nms).notify(any());
        verify(f.publisher).publish(com.rider.rideservice.websocket.RideEventMessage.builder()
                .event("RIDE_DISPUTE_OPENED").rideId("r").status("CREATED").disputeStatus("OPEN")
                .reason("COMPLETED_WITH_OVERRIDE").build());
    }

    @Test
    void theFrameCarriesTheRideStatusAndFare() {
        TripTestFixture f = new TripTestFixture();
        RideDisputes disputes = new RideDisputes(f.rideService, f.publisher);
        disputes.notifyOpened(RideRequestEntity.builder().id("r").customerId("c").status(RideStatus.PAYMENT_PENDING)
                .finalFare(new java.math.BigDecimal("90.00")).disputeStatus(DisputeStatus.OPEN)
                .disputeReason(DisputeReason.EARLY_DROP_DISPUTED_BY_CALL).build());

        verify(f.publisher).publish(com.rider.rideservice.websocket.RideEventMessage.builder()
                .event("RIDE_DISPUTE_OPENED").rideId("r").status("PAYMENT_PENDING")
                .finalFare(com.rider.rideservice.shared.Money.of(new java.math.BigDecimal("90.00"), "INR")).disputeStatus("OPEN")
                .reason("EARLY_DROP_DISPUTED_BY_CALL").build());
    }
}
