package com.railcab.train.irctc;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Asks IRCTC what really happened to a booking: first the {@code bookingdetails} enquiry by client
 * transaction id (the only identifier that endpoint accepts), then, when that yields a PNR without a clear
 * verdict, the PNR enquiry. The answer is mapped conservatively:
 * <ul>
 *   <li>{@code SUCCESS}: IRCTC shows a reserved ticket (success reason type, a PNR, or a confirmed passenger).</li>
 *   <li>{@code FAILED}: IRCTC knows the reservation and reports an explicit failure.</li>
 *   <li>{@code PENDING}: IRCTC knows the reservation but gives no verdict yet.</li>
 *   <li>{@code UNKNOWN}: IRCTC could not be asked (timeout, transport failure, open circuit, error status), or
 *       it answered ambiguously (an error message such as "Invalid Agent transaction Id", or no reservation).
 *       The caller must leave the booking pending and retry later; a failure is never inferred.</li>
 * </ul>
 * This method never throws.
 */
@Service
public class IrctcBookingStatusService implements IrctcBookingStatusLookup {

    private static final Logger log = LoggerFactory.getLogger(IrctcBookingStatusService.class);

    private final IrctcClient irctc;

    /**
     * Creates the service.
     *
     * @param irctc IRCTC transport
     */
    public IrctcBookingStatusService(IrctcClient irctc) {
        this.irctc = irctc;
    }

    @Override
    public IrctcBookingStatus lookup(String clientTxnId) {
        try {
            if (clientTxnId == null || clientTxnId.isBlank()) {
                return unknown(clientTxnId, null);
            }
            return doLookup(clientTxnId);
        } catch (RuntimeException e) {
            log.warn("irctc.status.lookup-failed reason={}", e.getClass().getSimpleName());
            return unknown(clientTxnId, null);
        }
    }

    private IrctcBookingStatus doLookup(String clientTxnId) {
        String url = irctc.properties().tktBaseUrl() + IrctcConstants.PATH_BOOKING_DETAILS + encode(clientTxnId);
        IrctcResult result = irctc.getResult(url, null, IrctcConstants.BOOKING_DETAILS_TIMEOUT);
        if (!result.isOk()) {
            // Timeout, transport failure, open circuit or an HTTP error: IRCTC did not give an answer.
            return unknown(clientTxnId, null);
        }
        JsonNode data = result.body();

        // IRCTC answers HTTP 200 even for errors; the errorMessage field is what says the lookup failed.
        String errorMessage = text(data, "errorMessage");
        if (errorMessage != null && !errorMessage.isBlank()) {
            return unknown(clientTxnId, data);
        }
        String reservationId = first(text(data, "reservationId"), text(data, "reservationID"));
        if (reservationId == null) {
            return unknown(clientTxnId, data);
        }
        String pnr = first(text(data, "pnrNumber"), text(data, "pnr"));
        String transactionId = first(text(data, "transactionId"), null);
        String reasonType = text(data, "reasonType") == null ? "" : text(data, "reasonType").trim();
        boolean successReason = "S".equals(reasonType) || "I".equals(reasonType);

        if (successReason || pnr != null || hasConfirmedPassenger(data.get("psgnDtlList"))) {
            return new IrctcBookingStatus(clientTxnId, Outcome.SUCCESS, pnr, reservationId, transactionId, data);
        }
        boolean explicitFailure = !reasonType.isEmpty() || notBlank(text(data, "bookingErrorMessage"));
        return new IrctcBookingStatus(clientTxnId, explicitFailure ? Outcome.FAILED : Outcome.PENDING, null,
                reservationId, transactionId, data);
    }

    /**
     * Asks the PNR enquiry about a ticket. A passenger list means IRCTC has issued the ticket (confirmed,
     * RAC or waitlisted), so the outcome is SUCCESS; anything else is UNKNOWN. Never throws.
     *
     * @param clientTxnId the booking reference to carry in the answer
     * @param pnr         the PNR
     * @return the IRCTC view
     */
    public IrctcBookingStatus lookupByPnr(String clientTxnId, String pnr) {
        try {
            if (pnr == null || pnr.isBlank()) {
                return unknown(clientTxnId, null);
            }
            IrctcResult result = irctc.getResult(irctc.properties().baseUrl() + IrctcConstants.PATH_PNR_ENQUIRY + encode(pnr), null, IrctcConstants.PNR_ENQUIRY_TIMEOUT);
            if (!result.isOk()) {
                return unknown(clientTxnId, null);
            }
            JsonNode list = result.body().get("psgnDtlList");
            if (list == null || !list.isArray() || list.isEmpty()) {
                return unknown(clientTxnId, result.body());
            }
            return new IrctcBookingStatus(clientTxnId, Outcome.SUCCESS, pnr, null, null, result.body());
        } catch (RuntimeException e) {
            log.warn("irctc.status.pnr-lookup-failed reason={}", e.getClass().getSimpleName());
            return unknown(clientTxnId, null);
        }
    }

    private static boolean hasConfirmedPassenger(JsonNode list) {
        if (list == null || !list.isArray()) {
            return false;
        }
        for (JsonNode p : list) {
            if (IrctcConstants.PASSENGER_CONFIRMED.equals(text(p, "currentStatus"))) {
                return true;
            }
        }
        return false;
    }

    private static IrctcBookingStatus unknown(String clientTxnId, JsonNode raw) {
        return new IrctcBookingStatus(clientTxnId, Outcome.UNKNOWN, null, null, null, raw);
    }

    private static String text(JsonNode obj, String field) {
        if (obj == null) {
            return null;
        }
        JsonNode v = obj.get(field);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static String first(String a, String b) {
        return a != null ? a : b;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
