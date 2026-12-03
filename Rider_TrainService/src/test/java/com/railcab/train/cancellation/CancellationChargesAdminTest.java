package com.railcab.train.cancellation;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The admin fee preview prices any live booking by id, with no owner check, and refuses the estimate mode. */
class CancellationChargesAdminTest {

    private final CancellationStore store = mock(CancellationStore.class);
    private final CancellationChargesService service = new CancellationChargesService(store,
            Clock.fixed(Instant.parse("2026-10-06T10:00:00Z"), ZoneOffset.UTC));

    private TrainBooking booking() {
        TrainBooking b = new TrainBooking();
        b.setId(5L);
        b.setUserId("customer-1");
        b.setClientTxnId("TXN1");
        b.setPnr("1234567890");
        b.setJClass("3A");
        b.setJQuota("GN");
        b.setJourneyDate(LocalDate.of(2026, 10, 20));
        b.setTicketFare(new BigDecimal("2000.00"));
        b.setBookingResponse("{\"departureTime\":\"17:30\",\"passengerList\":["
                + "{\"name\":[\"Asha\"],\"currentStatus\":\"CNF\"},{\"name\":[\"Ravi\"],\"currentStatus\":\"CNF\"}]}");
        return b;
    }

    @Test
    void pricesAnotherUsersBookingThroughTheAdminLookup() {
        when(store.loadAny(5L)).thenReturn(booking());

        LifecycleOutput out = service.chargesForAdmin(5L, "YNNNNN");

        assertThat(out.confirmed()).isTrue();
        assertThat(out.data()).containsEntry("mode", "irctc").containsEntry("bookingId", 5L).containsEntry("psgnToken", "YNNNNN");
        // Two passengers share 2000 -> 1000 each; more than 48 h ahead in 3A is a flat 180 + 5% GST.
        assertThat(((com.railcab.train.common.money.Money) out.data().get("irctcCancellationCharge")).value()).isEqualByComparingTo("189.00");
        assertThat(((com.railcab.train.common.money.Money) out.data().get("irctcRefundAmount")).value()).isEqualByComparingTo("811.00");
        verify(store, never()).loadOwned(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void anUnknownBookingIs404AndABadTokenIs400() {
        when(store.loadAny(9L)).thenThrow(TrainException.notFound("Booking not found"));
        assertThatThrownBy(() -> service.chargesForAdmin(9L, "YNNNNN")).isInstanceOf(TrainException.class)
                .hasMessage("Booking not found");
        assertThatThrownBy(() -> service.chargesForAdmin(5L, "YN")).isInstanceOf(TrainException.class);
        assertThatThrownBy(() -> service.chargesForAdmin(5L, null)).isInstanceOf(TrainException.class);
    }

    @Test
    void aBookingWithoutAnIrctcConfirmationCannotBePriced() {
        TrainBooking b = booking();
        b.setBookingResponse(null);
        when(store.loadAny(5L)).thenReturn(b);
        assertThatThrownBy(() -> service.chargesForAdmin(5L, "YNNNNN")).isInstanceOf(TrainException.class)
                .hasMessageContaining("no IRCTC confirmation");
    }
}
