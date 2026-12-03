package com.railcab.train.admin.alert;

import com.railcab.train.admin.alert.dto.TrainAlertItem;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.PageResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminAlertServiceTest {

    private static TrainBooking booking(long id, String updated) {
        TrainBooking b = new TrainBooking();
        b.setId(id);
        b.setClientTxnId("C" + id);
        b.setPaidAmount(new BigDecimal("100"));
        b.setUpdatedAt(OffsetDateTime.parse(updated));
        return b;
    }

    @Test
    void criticalComesFirstThenNewestAndABookingAppearsOncePerType() {
        TrainBookingRepository repo = mock(TrainBookingRepository.class);
        TrainBooking stuck = booking(1, "2026-10-07T10:00:00Z");
        TrainBooking failed = booking(2, "2026-10-06T10:00:00Z");
        when(repo.findReconciliationQueue(anyString(), anyInt(), anyInt()))
                .thenReturn(new PageResult<>(List.of(), 0, 0, 50, 0, 0, true, true, true));
        when(repo.findFailedWithCapturedPayment(anyInt())).thenReturn(List.of());
        when(repo.findByRefundStatus(anyString(), anyInt())).thenReturn(List.of(failed));
        when(repo.findStuckRefunds(anyInt())).thenReturn(List.of(stuck, stuck));
        when(repo.findFlaggedForRefund(anyInt())).thenReturn(List.of());

        List<TrainAlertItem> out = new AdminAlertService(repo).alerts();

        assertThat(out).extracting(TrainAlertItem::id).containsExactly("REFUND_FAILED:2", "REFUND_STUCK:1");
        assertThat(out.get(0).severity()).isEqualTo("critical");
        assertThat(out.get(1).amount().value()).isEqualByComparingTo("100");
    }

    @Test
    void emptyWhenNothingNeedsAttention() {
        TrainBookingRepository repo = mock(TrainBookingRepository.class);
        when(repo.findReconciliationQueue(anyString(), anyInt(), anyInt()))
                .thenReturn(new PageResult<>(List.of(), 0, 0, 50, 0, 0, true, true, true));
        assertThat(new AdminAlertService(repo).alerts()).isEmpty();
    }
}
