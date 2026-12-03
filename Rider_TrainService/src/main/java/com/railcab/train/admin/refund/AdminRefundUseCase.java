package com.railcab.train.admin.refund;

import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.admin.refund.dto.BookingSyncResult;
import com.railcab.train.admin.refund.dto.CancellationRefundActionResult;
import com.railcab.train.admin.refund.dto.RefundActionResult;
import com.railcab.train.admin.refund.dto.RefundsSyncResponse;

import java.util.List;

/** Admin refund screens: lists and the manual refund / sync actions. */
public interface AdminRefundUseCase {

    /**
     * Refund list. Without filters: refunded, cancelled and partially cancelled bookings.
     *
     * @param refundStatus optional refund state filter (NONE, PENDING, PROCESSING, REFUNDED, FAILED)
     * @param flagged      true to list only bookings reconciliation flagged for refund
     * @return up to 200 bookings, newest first (oldest first for the filtered variants)
     */
    List<TrainBookingItem> list(String refundStatus, boolean flagged);

    /** @return paid bookings that never got a PNR */
    List<TrainBookingItem> stuck();

    /**
     * Settles every refund that is {@code PROCESSING}.
     *
     * @param actor admin user id
     * @return how many reached a final state
     */
    RefundsSyncResponse syncAll(String actor);

    /**
     * Refunds a booking that never produced a ticket.
     *
     * @param bookingId the booking
     * @param actor     admin user id
     * @return the result
     */
    RefundActionResult refundNoTicket(Long bookingId, String actor);

    /**
     * Refunds what IRCTC's cancellation response says is owed and is not refunded yet.
     *
     * @param bookingId the booking
     * @param actor     admin user id
     * @return the result
     */
    CancellationRefundActionResult refundCancellation(Long bookingId, String actor);

    /**
     * Re-checks the booking with IRCTC and settles an in-progress refund.
     *
     * @param bookingId the booking
     * @param actor     admin user id
     * @return the booking and what was found
     */
    BookingSyncResult sync(Long bookingId, String actor);
}
