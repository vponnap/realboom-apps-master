package com.railcab.train.cancellation;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.CancellationStore.Mode;
import com.railcab.train.cancellation.CancellationStore.Prepared;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin variants of the store's reservation: no owner scoping, admin id and reason recorded, same idempotency. */
class CancellationStoreAdminTest {

    private static final String RESPONSE = "{\"reservationId\":\"RES1\",\"passengerList\":[{\"currentStatus\":\"CNF\"}]}";

    private final TrainBookingRepository bookings = mock(TrainBookingRepository.class);
    private final TrainCancellationRepository cancellations = mock(TrainCancellationRepository.class);
    private final CancellationStore store = new CancellationStore(bookings, cancellations);
    private TrainBooking booking;

    @BeforeEach
    void setUp() {
        booking = new TrainBooking();
        booking.setId(5L);
        booking.setUserId("customer-1");
        booking.setClientTxnId("TXN1");
        booking.setIrctcBookingStatus("SUCCESS");
        booking.setReservationId("RES1");
        booking.setBookingResponse(RESPONSE);
        when(bookings.findById(5L)).thenReturn(Optional.of(booking));
        when(cancellations.findByBookingId(5L)).thenReturn(List.of());
        when(cancellations.save(any())).thenAnswer(i -> {
            TrainCancellation c = i.getArgument(0);
            c.setId(77L);
            return c;
        });
    }

    @Test
    void loadAnyFindsABookingOfAnotherUserWhileLoadOwnedStillRefuses() {
        assertThat(store.loadAny(5L)).isSameAs(booking);
        assertThatThrownBy(() -> store.loadOwned(5L, "somebody-else")).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        when(bookings.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> store.loadAny(404L)).isInstanceOf(TrainException.class);
    }

    @Test
    void adminReservationRecordsTheAdminAndTheReasonOnTheRow() {
        Prepared p = store.prepareCancelAsAdmin(5L, "adm-1", "YNNNNN", "customer called");

        assertThat(p.mode()).isEqualTo(Mode.PROCEED);
        assertThat(p.reservationId()).isEqualTo("RES1");
        TrainCancellation row = p.row();
        assertThat(row.getCreatedBy()).isEqualTo("adm-1");
        assertThat(row.getUpdatedBy()).isEqualTo("adm-1");
        assertThat(row.getCancelReason()).isEqualTo("customer called");
        assertThat(row.getTdrStatus()).isEqualTo("PENDING_VERIFICATION");
        assertThat(row.getAgentCanTxnId()).startsWith("CAN");
    }

    @Test
    void ownerReservationStaysOwnerScopedAndHasNoReason() {
        assertThatThrownBy(() -> store.prepareCancel(5L, "adm-1", "YNNNNN")).isInstanceOf(TrainException.class);
        verify(cancellations, never()).save(any());

        Prepared p = store.prepareCancel(5L, "customer-1", "YNNNNN");
        assertThat(p.row().getCancelReason()).isNull();
        assertThat(p.row().getCreatedBy()).isEqualTo("customer-1");
    }

    @Test
    void sameAdminRequestTwiceFindsTheExistingRowInsteadOfCancellingTwice() {
        TrainCancellation existing = new TrainCancellation();
        existing.setId(77L);
        existing.setAgentCanTxnId("CANX");
        existing.setPsgnToken("YNNNNN");
        existing.setTdrStatus("PENDING");
        when(cancellations.findByBookingId(5L)).thenReturn(List.of(existing));

        Prepared p = store.prepareCancelAsAdmin(5L, "adm-1", "YNNNNN", "customer called");

        assertThat(p.mode()).isEqualTo(Mode.ALREADY_DONE);
        verify(cancellations, never()).save(any());
    }

    @Test
    void anAlreadyCancelledBookingIsReportedNotRecancelled() {
        booking.setIrctcBookingStatus("CANCELLED");
        assertThat(store.prepareCancelAsAdmin(5L, "adm-1", "YNNNNN", "r").mode()).isEqualTo(Mode.ALREADY_CANCELLED);
    }

    @Test
    void adminTdrReservationRecordsAdminAndReasonAndIsIdempotent() {
        Prepared p = store.prepareTdrAsAdmin(5L, "adm-1", "YNNNNN", "3", "train cancelled");
        assertThat(p.mode()).isEqualTo(Mode.PROCEED);
        assertThat(p.row().getCreatedBy()).isEqualTo("adm-1");
        assertThat(p.row().getCancelReason()).isEqualTo("train cancelled");
        assertThat(p.row().getTdrStatus()).isEqualTo("TDR_PENDING_VERIFICATION");

        TrainCancellation filed = p.row();
        filed.setTdrStatus("FILED");
        when(cancellations.findByAgentCanTxnId(filed.getAgentCanTxnId())).thenReturn(Optional.of(filed));
        assertThat(store.prepareTdrAsAdmin(5L, "adm-1", "YNNNNN", "3", "train cancelled").mode()).isEqualTo(Mode.ALREADY_DONE);
    }
}
