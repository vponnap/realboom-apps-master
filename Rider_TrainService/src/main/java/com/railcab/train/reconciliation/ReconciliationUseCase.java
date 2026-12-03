package com.railcab.train.reconciliation;

import com.railcab.train.common.PageResult;
import com.railcab.train.reconciliation.dto.ReconciliationOutcome;
import com.railcab.train.reconciliation.dto.ReconciliationPendingItem;
import com.railcab.train.reconciliation.dto.ReconciliationQueueItem;
import com.railcab.train.reconciliation.dto.ReconciliationStatusResponse;
import com.railcab.train.reconciliation.dto.ReconciliationToggleResponse;
import com.railcab.train.reconciliation.dto.UnverifiedPaymentItem;

import java.util.List;

/** Admin view and control of the reconciliation job. */
public interface ReconciliationUseCase {

    /** State of the job on this instance. */
    ReconciliationStatusResponse status();

    /** Resumes the job on this instance (clears the pause flag). */
    ReconciliationToggleResponse start();

    /** Pauses the job on this instance until restart or {@link #start()}. */
    ReconciliationToggleResponse stop();

    /** Paid bookings still waiting for an IRCTC outcome. */
    List<ReconciliationPendingItem> pending();

    /**
     * The reconciliation queue.
     *
     * @param irctcStatus IRCTC status to list (default PENDING)
     * @param page        zero-based page
     * @param size        page size
     */
    PageResult<ReconciliationQueueItem> queue(String irctcStatus, int page, int size);

    /**
     * Reconciles one booking now.
     *
     * @param bookingId booking id
     * @param actor     admin user id
     */
    ReconciliationOutcome retry(Long bookingId, String actor);

    /** Payment orders older than the threshold that the client never verified. */
    List<UnverifiedPaymentItem> unverifiedPayments();
}
