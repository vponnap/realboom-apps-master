package com.railcab.train.cancellation;

import com.railcab.train.cancellation.dto.CancelRequest;
import com.railcab.train.cancellation.dto.CancellationChargesRequest;
import com.railcab.train.cancellation.dto.ChangeBoardingPointRequest;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.cancellation.dto.OptVikalpRequest;

import java.util.Map;

/**
 * Post-booking IRCTC servicing: cancellation charges, cancel, TDR, boarding point, Vikalp and refund
 * details. Every method acts on a booking owned by the caller (booking id AND user id; a mismatch is a
 * 404). A call to IRCTC whose outcome is unknown (timeout, transport failure, circuit open) is never
 * reported as success or as failure: the output is then {@code confirmed == false} and reconciliation
 * settles it later.
 */
public interface TrainCancellationUseCase {

    /**
     * Result of a servicing call.
     *
     * @param confirmed true when IRCTC's answer is known and successful; false when the outcome is still
     *                  being confirmed with IRCTC (the caller should answer 202)
     * @param message   customer-facing message
     * @param data      response payload; field names are those the mobile apps already use
     */
    record LifecycleOutput(boolean confirmed, String message, Map<String, Object> data) {
    }

    /** Charges for a live booking or a pre-booking estimate. */
    LifecycleOutput cancellationCharges(ChargesInput input);

    /** Cancels the passengers flagged in the token. */
    LifecycleOutput cancel(CancelInput input);

    /** Files a TDR claim. */
    LifecycleOutput fileTdr(TdrInput input);

    /** Changes the boarding point. */
    LifecycleOutput changeBoardingPoint(BoardingInput input);

    /** Lists the Vikalp alternate trains. */
    LifecycleOutput vikalpTrains(BookingInput input);

    /** Opts for Vikalp alternate trains. */
    LifecycleOutput optVikalp(OptVikalpInput input);

    /** Fetches TDR details from IRCTC booking history. */
    LifecycleOutput tdrDetails(TdrDetailsInput input);

    /** Fetches refund details of one cancellation from IRCTC. */
    LifecycleOutput refundDetails(RefundDetailsInput input);

    /**
     * Prices the cancellation of any live booking for an admin (no owner scoping; the gateway privilege is the
     * authorisation).
     */
    LifecycleOutput adminCancellationCharges(AdminChargesInput input);

    /**
     * Cancels the flagged passengers of any booking on the customer's behalf. Same reservation, idempotency,
     * IRCTC call, recording and notification as {@link #cancel}; the acting admin and the reason are recorded
     * on the cancellation row.
     */
    LifecycleOutput adminCancel(AdminCancelInput input);

    /** Files a TDR for any booking on the customer's behalf; the admin and reason are recorded on the row. */
    LifecycleOutput adminFileTdr(AdminTdrInput input);

    /** @param bookingId booking id @param psgnToken six Y/N passenger flags */
    record AdminChargesInput(Long bookingId, String psgnToken) {
    }

    /**
     * @param adminId   UAM id of the acting admin (from the token)
     * @param bookingId booking id from the path
     * @param psgnToken six Y/N passenger flags
     * @param reason    why the admin cancels
     */
    record AdminCancelInput(String adminId, Long bookingId, String psgnToken, String reason) {
    }

    /**
     * @param adminId   UAM id of the acting admin (from the token)
     * @param bookingId booking id from the path
     * @param request   the TDR request
     * @param reason    why the admin files the TDR
     */
    record AdminTdrInput(String adminId, Long bookingId, FileTdrRequest request, String reason) {
    }

    /** @param userId UAM user id of the caller */
    record ChargesInput(String userId, CancellationChargesRequest request) {
    }

    /** @param bookingId booking id from the path */
    record BookingInput(String userId, Long bookingId) {
    }

    record CancelInput(String userId, Long bookingId, CancelRequest request) {
    }

    record TdrInput(String userId, Long bookingId, FileTdrRequest request) {
    }

    record BoardingInput(String userId, Long bookingId, ChangeBoardingPointRequest request) {
    }

    record OptVikalpInput(String userId, Long bookingId, OptVikalpRequest request) {
    }

    /** @param currentStatus IRCTC current-status filter, default {@code T} */
    record TdrDetailsInput(String userId, Long bookingId, String currentStatus) {
    }

    /** @param cancellationIndex zero-based index into the booking's cancellations; negative counts from the end */
    record RefundDetailsInput(String userId, Long bookingId, int cancellationIndex) {
    }
}
