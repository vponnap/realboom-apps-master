package com.railcab.train.irctc;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Asks IRCTC what really happened to a booking, by our client transaction id. This server-side answer
 * is the source of truth for a booking's outcome: the web view callback and the customer's app are
 * never trusted on their own.
 */
public interface IrctcBookingStatusLookup {

    /**
     * @return the IRCTC view of the booking; {@link Outcome#UNKNOWN} when IRCTC could not be asked or
     *         did not answer (callers must then leave the booking PENDING and retry later)
     */
    IrctcBookingStatus lookup(String clientTxnId);

    /** Final or interim outcome as reported by IRCTC. */
    enum Outcome { SUCCESS, FAILED, PENDING, UNKNOWN }

    /**
     * @param pnr           ticket PNR when {@code outcome} is SUCCESS
     * @param reservationId IRCTC reservation id, if any
     * @param transactionId IRCTC transaction id, if any
     * @param raw           the IRCTC response, for storage in the booking's response column
     */
    record IrctcBookingStatus(String clientTxnId, Outcome outcome, String pnr, String reservationId,
                              String transactionId, JsonNode raw) {
    }
}
