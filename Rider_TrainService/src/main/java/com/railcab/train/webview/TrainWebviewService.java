package com.railcab.train.webview;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.booking.BookingConstants;
import com.railcab.train.booking.BookingJson;
import com.railcab.train.booking.BookingLinks;
import com.railcab.train.booking.BookingWriter;
import com.railcab.train.booking.BookingWriter.AppliedOutcome;
import com.railcab.train.booking.CallbackSigner;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.irctc.IrctcBookingStatusLookup;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.irctc.IrctcBookingStatusLookup.Outcome;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.notification.TrainNotifier;
import com.railcab.train.notification.TrainNotifier.Event;
import com.railcab.train.notification.TrainNotifier.Recipient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Implements {@link TrainWebviewUseCase}.
 *
 * <p>Return callback rules (all enforced here): the signature is verified in constant time; the nonce is
 * consumed atomically so a replay is rejected; the booking must be PAID; the posted payload is
 * <em>ignored</em> and the outcome is taken from {@link IrctcBookingStatusLookup}; the user is notified
 * after the database update, never inside a transaction.
 */
@Service
public class TrainWebviewService implements TrainWebviewUseCase {

    private static final Logger log = LoggerFactory.getLogger(TrainWebviewService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TrainBookingRepository bookings;
    private final BookingWriter writer;
    private final CallbackSigner signer;
    private final BookingLinks links;
    private final IrctcProperties irctcProperties;
    private final IrctcBookingStatusLookup statusLookup;
    private final TrainNotifier notifier;
    private final BookingJson json;

    /**
     * @param bookings        booking port
     * @param writer          short DB transactions
     * @param signer          link signer
     * @param links           signed link builder
     * @param irctcProperties IRCTC endpoints
     * @param statusLookup    server-side IRCTC outcome lookup
     * @param notifier        user notifications
     * @param json            JSON helper
     */
    public TrainWebviewService(TrainBookingRepository bookings, BookingWriter writer, CallbackSigner signer,
                               BookingLinks links, IrctcProperties irctcProperties,
                               IrctcBookingStatusLookup statusLookup, TrainNotifier notifier, BookingJson json) {
        this.bookings = bookings;
        this.writer = writer;
        this.signer = signer;
        this.links = links;
        this.irctcProperties = irctcProperties;
        this.statusLookup = statusLookup;
        this.notifier = notifier;
        this.json = json;
    }

    @Override
    public PageOutput renderWebview(WebviewInput input) {
        String clientTxnId = input.clientTxnId();
        TrainBooking b = validBooking(clientTxnId);
        if (b == null || !webviewSignatureOk(b, input.sig())) {
            return html(HttpStatus.NOT_FOUND, WebviewHtml.message("Link not valid", WebviewConstants.MSG_LINK_NOT_VALID, 0));
        }
        if (BookingConstants.IRCTC_SUCCESS.equalsIgnoreCase(b.getIrctcBookingStatus())) {
            return html(HttpStatus.OK, WebviewHtml.message("Booking already confirmed",
                    "Your ticket has been booked. Check the app for your PNR.", 0));
        }
        if (!BookingConstants.PAYMENT_PAID.equalsIgnoreCase(b.getLocalPaymentStatus())) {
            return html(HttpStatus.CONFLICT, WebviewHtml.message("Payment not yet verified",
                    "Please complete payment in the app before proceeding.", 8));
        }
        if (b.getCallbackConsumedAt() != null) {
            return html(HttpStatus.CONFLICT, WebviewHtml.message("Link already used",
                    "This booking has already been handed over to IRCTC. Check the app for the result.", 0));
        }

        String nonce = newCspNonce();
        String wsapLoginUrl = irctcProperties.wsapLoginUrl();
        WebviewHtml.HandoffPage page = new WebviewHtml.HandoffPage(wsapLoginUrl, b.getIrctcUserLogin(), clientTxnId,
                links.returnUrl(clientTxnId, b.getCallbackNonce()), b.getTrainNo(), b.getJClass(), b.getFromStn(), b.getToStn());
        log.info("train.webview.handoff bookingId={}", b.getId());
        return new PageOutput(HttpStatus.OK, MediaType.TEXT_HTML, WebviewHtml.handoffCsp(wsapLoginUrl, nonce),
                WebviewHtml.handoff(page, nonce));
    }

    @Override
    public PageOutput handleReturn(ReturnInput input) {
        String clientTxnId = input.clientTxnId();
        if (clientTxnId == null || !BookingConstants.CLIENT_TXN_ID_PATTERN.matcher(clientTxnId).matches()) {
            return error(HttpStatus.NOT_FOUND, "not_found");
        }
        TrainBooking b = bookings.findByClientTxnId(clientTxnId).orElse(null);
        if (b == null) {
            return error(HttpStatus.NOT_FOUND, "not_found");
        }
        if (!returnSignatureOk(b, input.sig())) {
            log.warn("train.webview.return_rejected bookingId={} reason=signature", b.getId());
            return error(HttpStatus.FORBIDDEN, "invalid_signature");
        }
        if (!BookingConstants.PAYMENT_PAID.equalsIgnoreCase(b.getLocalPaymentStatus())) {
            log.warn("train.webview.return_rejected bookingId={} reason=not_paid", b.getId());
            return error(HttpStatus.CONFLICT, "payment_not_verified");
        }
        int consumed = bookings.consumeCallbackNonce(clientTxnId, b.getCallbackNonce(), OffsetDateTime.now());
        if (consumed != 1) {
            log.warn("train.webview.return_rejected bookingId={} reason=replay", b.getId());
            return error(HttpStatus.CONFLICT, "already_processed");
        }

        IrctcBookingStatus status = lookup(clientTxnId);
        AppliedOutcome applied = writer.applyIrctcOutcome(clientTxnId, status, OffsetDateTime.now());
        log.info("train.webview.return_processed bookingId={} outcome={} applied={}", b.getId(), applied.irctcStatus(), applied.changed());
        notifyOutcome(applied);
        return resultPage(applied);
    }

    private IrctcBookingStatus lookup(String clientTxnId) {
        try {
            IrctcBookingStatus status = statusLookup.lookup(clientTxnId);
            if (status != null && status.outcome() != null) {
                return status;
            }
        } catch (RuntimeException e) {
            log.warn("train.webview.lookup_failed type={}", e.getClass().getSimpleName());
        }
        return new IrctcBookingStatus(clientTxnId, Outcome.UNKNOWN, null, null, null, null);
    }

    private void notifyOutcome(AppliedOutcome applied) {
        if (!applied.changed()) {
            return;
        }
        TrainBooking b = applied.booking();
        Event event;
        if (BookingConstants.IRCTC_SUCCESS.equals(applied.irctcStatus())) {
            event = Event.BOOKING_CONFIRMED;
        } else if (BookingConstants.IRCTC_FAILED.equals(applied.irctcStatus())) {
            event = Event.BOOKING_FAILED;
        } else {
            return;
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("clientTxnId", b.getClientTxnId());
        params.put("trainNumber", b.getTrainNo());
        params.put("trainName", b.getTrainName() == null ? "" : b.getTrainName());
        params.put("from", b.getFromStn());
        params.put("to", b.getToStn());
        params.put("journeyDate", b.getJourneyDate() == null ? "" : b.getJourneyDate().toString());
        params.put("amount", b.getPaidAmount() == null ? "" : b.getPaidAmount().toPlainString());
        if (event == Event.BOOKING_CONFIRMED) {
            params.put("pnr", b.getPnr() == null ? "" : b.getPnr());
        }
        try {
            notifier.notifyUser(new Recipient(b.getUserId(), b.getContactEmail(), b.getContactMobile()), event, params);
        } catch (RuntimeException e) {
            log.warn("train.webview.notify_failed bookingId={} type={}", b.getId(), e.getClass().getSimpleName());
        }
    }

    private PageOutput resultPage(AppliedOutcome applied) {
        TrainBooking b = applied.booking();
        ObjectNode payload = json.mapper().createObjectNode();
        payload.put("irctc_status", applied.irctcStatus());
        JsonNode verified = json.parseOrEmptyObject(b.getBookingResponse());
        payload.set("booking_response", verified);
        String pnr = BookingConstants.IRCTC_SUCCESS.equals(applied.irctcStatus()) ? b.getPnr() : null;
        return html(HttpStatus.OK, WebviewHtml.result(applied.irctcStatus(), pnr, payload.toString()));
    }

    private boolean webviewSignatureOk(TrainBooking b, String sig) {
        return b.getCallbackNonce() != null && signer.verifyWebview(b.getClientTxnId(), b.getCallbackNonce(), sig);
    }

    private boolean returnSignatureOk(TrainBooking b, String sig) {
        return b.getCallbackNonce() != null && signer.verifyReturn(b.getClientTxnId(), b.getCallbackNonce(), sig);
    }

    private TrainBooking validBooking(String clientTxnId) {
        if (clientTxnId == null || !BookingConstants.CLIENT_TXN_ID_PATTERN.matcher(clientTxnId).matches()) {
            return null;
        }
        return bookings.findByClientTxnId(clientTxnId).orElse(null);
    }

    private static PageOutput html(HttpStatus status, String body) {
        return new PageOutput(status, MediaType.TEXT_HTML, WebviewConstants.RESULT_CSP, body);
    }

    private static PageOutput error(HttpStatus status, String code) {
        return new PageOutput(status, MediaType.APPLICATION_JSON, WebviewConstants.RESULT_CSP, "{\"error\":\"" + code + "\"}");
    }

    private static String newCspNonce() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
