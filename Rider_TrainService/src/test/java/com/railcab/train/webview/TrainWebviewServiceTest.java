package com.railcab.train.webview;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.BookingJson;
import com.railcab.train.booking.BookingLinks;
import com.railcab.train.booking.BookingWriter;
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
import com.railcab.train.webview.TrainWebviewUseCase.PageOutput;
import com.railcab.train.webview.TrainWebviewUseCase.ReturnInput;
import com.railcab.train.webview.TrainWebviewUseCase.WebviewInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TrainWebviewServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TXN = "TXN12345678";
    private static final String NONCE = "ab".repeat(32);

    private TrainBookingRepository repo;
    private IrctcBookingStatusLookup lookup;
    private TrainNotifier notifier;
    private CallbackSigner signer;
    private TrainWebviewService service;
    private TrainBooking booking;

    @BeforeEach
    void setUp() {
        repo = mock(TrainBookingRepository.class);
        lookup = mock(IrctcBookingStatusLookup.class);
        notifier = mock(TrainNotifier.class);
        signer = new CallbackSigner("a-long-test-secret-value-0123456789");
        BookingLinks links = new BookingLinks(signer, "https://svc.test");
        IrctcProperties props = new IrctcProperties("b", "t", "tb", "ur", "a", "p", "https://irctc.test/wsap/login",
                null, null, null, null, null);

        booking = new TrainBooking();
        booking.setId(5L);
        booking.setUserId("user-1");
        booking.setClientTxnId(TXN);
        booking.setIrctcUserLogin("irctcuser");
        booking.setTrainNo("12951");
        booking.setTrainName("Mumbai Rajdhani");
        booking.setJClass("3A");
        booking.setFromStn("NDLS");
        booking.setToStn("BCT");
        booking.setContactEmail("a@b.c");
        booking.setContactMobile("9876543210");
        booking.setPaidAmount(new BigDecimal("1055.68"));
        booking.setLocalPaymentStatus("PAID");
        booking.setRazorpayPaymentId("pay_1");
        booking.setIrctcBookingStatus("PENDING");
        booking.setCallbackNonce(NONCE);

        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.of(booking));
        when(repo.consumeCallbackNonce(eq(TXN), eq(NONCE), any(OffsetDateTime.class))).thenReturn(1);
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service = new TrainWebviewService(repo, new BookingWriter(repo), signer, links, props, lookup, notifier,
                new BookingJson(MAPPER));
    }

    private ReturnInput returnInput(String sig) {
        return new ReturnInput(TXN, sig);
    }

    private String goodReturnSig() {
        return signer.signReturn(TXN, NONCE);
    }

    private static IrctcBookingStatus status(Outcome outcome, String pnr) throws Exception {
        JsonNode raw = MAPPER.readTree("{\"pnrNumber\":\"" + (pnr == null ? "" : pnr) + "\",\"reasonType\":\"S\"}");
        return new IrctcBookingStatus(TXN, outcome, pnr, "RES-1", "TRX-1", raw);
    }

    // ---- return callback: authentication ----

    @Test
    void returnWithABadSignatureIsForbiddenAndDoesNothing() {
        PageOutput out = service.handleReturn(returnInput("not-the-signature"));

        assertThat(out.status()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(repo, never()).consumeCallbackNonce(anyString(), anyString(), any());
        verifyNoInteractions(lookup, notifier);
    }

    @Test
    void returnWithoutASignatureOrWithTheWebviewSignatureIsForbidden() {
        assertThat(service.handleReturn(returnInput(null)).status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(service.handleReturn(returnInput(signer.signWebview(TXN, NONCE))).status()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(lookup, notifier);
    }

    @Test
    void returnForAnUnknownOrMalformedBookingIs404() {
        when(repo.findByClientTxnId("UNKNOWN12345")).thenReturn(Optional.empty());
        assertThat(service.handleReturn(new ReturnInput("UNKNOWN12345", "x")).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.handleReturn(new ReturnInput("../etc", "x")).status()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(lookup);
    }

    @Test
    void returnForABookingThatIsNotPaidIsAConflictAndKeepsTheNonce() {
        booking.setLocalPaymentStatus("PENDING");

        PageOutput out = service.handleReturn(returnInput(goodReturnSig()));

        assertThat(out.status()).isEqualTo(HttpStatus.CONFLICT);
        verify(repo, never()).consumeCallbackNonce(anyString(), anyString(), any());
        verifyNoInteractions(lookup, notifier);
        assertThat(booking.getPnr()).isNull();
    }

    @Test
    void aReplayedReturnIsRejectedWithoutTouchingTheBooking() {
        when(repo.consumeCallbackNonce(eq(TXN), eq(NONCE), any(OffsetDateTime.class))).thenReturn(0);

        PageOutput out = service.handleReturn(returnInput(goodReturnSig()));

        assertThat(out.status()).isEqualTo(HttpStatus.CONFLICT);
        verifyNoInteractions(lookup, notifier);
        verify(repo, never()).save(any());
    }

    // ---- return callback: outcome comes from IRCTC, not from the caller ----

    @Test
    void successIsTakenFromTheIrctcLookupAndTheUserIsNotified() throws Exception {
        when(lookup.lookup(TXN)).thenReturn(status(Outcome.SUCCESS, "4512345678"));

        PageOutput out = service.handleReturn(returnInput(goodReturnSig()));

        assertThat(out.status()).isEqualTo(HttpStatus.OK);
        assertThat(booking.getIrctcBookingStatus()).isEqualTo("SUCCESS");
        assertThat(booking.getPnr()).isEqualTo("4512345678");
        assertThat(booking.getReservationId()).isEqualTo("RES-1");
        assertThat(booking.getTransactionId()).isEqualTo("TRX-1");
        assertThat(booking.getBookingResponse()).contains("\"pnrNumber\":\"4512345678\"");
        assertThat(booking.getRefundFlaggedAt()).isNull();
        assertThat(out.body()).contains("4512345678").contains("booking-data").contains("\"irctc_status\":\"SUCCESS\"");
        assertThat(out.csp()).contains("default-src 'none'");

        ArgumentCaptor<Map<String, String>> params = ArgumentCaptor.forClass(Map.class);
        verify(notifier).notifyUser(eq(new Recipient("user-1", "a@b.c", "9876543210")), eq(Event.BOOKING_CONFIRMED), params.capture());
        assertThat(params.getValue()).containsEntry("pnr", "4512345678").containsEntry("trainNumber", "12951");
    }

    @Test
    void failedFlagsTheCapturedPaymentForRefundAndNotifiesAfterwards() throws Exception {
        when(lookup.lookup(TXN)).thenReturn(status(Outcome.FAILED, null));

        PageOutput out = service.handleReturn(returnInput(goodReturnSig()));

        assertThat(out.status()).isEqualTo(HttpStatus.OK);
        assertThat(booking.getIrctcBookingStatus()).isEqualTo("FAILED");
        assertThat(booking.getPnr()).isNull();
        assertThat(booking.getRefundFlaggedAt()).isNotNull();
        assertThat(out.body()).contains("could not be completed");
        verify(notifier).notifyUser(any(Recipient.class), eq(Event.BOOKING_FAILED), anyMap());
    }

    @Test
    void unknownLeavesThePendingBookingForReconciliation() throws Exception {
        when(lookup.lookup(TXN)).thenReturn(new IrctcBookingStatus(TXN, Outcome.UNKNOWN, null, null, null, null));

        PageOutput out = service.handleReturn(returnInput(goodReturnSig()));

        assertThat(out.status()).isEqualTo(HttpStatus.OK);
        assertThat(booking.getIrctcBookingStatus()).isEqualTo("PENDING");
        assertThat(booking.getPnr()).isNull();
        assertThat(booking.getNextReconciliationAt()).isNotNull();
        assertThat(booking.getRefundFlaggedAt()).isNull();
        assertThat(out.body()).contains("being confirmed").contains("\"irctc_status\":\"PENDING\"");
        verifyNoInteractions(notifier);
    }

    @Test
    void pendingBehavesLikeUnknown() throws Exception {
        when(lookup.lookup(TXN)).thenReturn(status(Outcome.PENDING, null));

        service.handleReturn(returnInput(goodReturnSig()));

        assertThat(booking.getIrctcBookingStatus()).isEqualTo("PENDING");
        assertThat(booking.getNextReconciliationAt()).isNotNull();
        verifyNoInteractions(notifier);
    }

    @Test
    void aFailingLookupIsTreatedAsUnknown() {
        when(lookup.lookup(TXN)).thenThrow(new IllegalStateException("boom"));

        PageOutput out = service.handleReturn(returnInput(goodReturnSig()));

        assertThat(out.status()).isEqualTo(HttpStatus.OK);
        assertThat(booking.getIrctcBookingStatus()).isEqualTo("PENDING");
        assertThat(booking.getNextReconciliationAt()).isNotNull();
    }

    @Test
    void aSuccessWithoutAPnrIsNotTrusted() throws Exception {
        when(lookup.lookup(TXN)).thenReturn(status(Outcome.SUCCESS, null));

        service.handleReturn(returnInput(goodReturnSig()));

        assertThat(booking.getIrctcBookingStatus()).isEqualTo("PENDING");
        assertThat(booking.getPnr()).isNull();
        verifyNoInteractions(notifier);
    }

    @Test
    void anAlreadyTicketedBookingIsNeverDowngraded() throws Exception {
        booking.setIrctcBookingStatus("SUCCESS");
        booking.setPnr("111");
        when(lookup.lookup(TXN)).thenReturn(status(Outcome.FAILED, null));

        service.handleReturn(returnInput(goodReturnSig()));

        assertThat(booking.getIrctcBookingStatus()).isEqualTo("SUCCESS");
        assertThat(booking.getPnr()).isEqualTo("111");
        assertThat(booking.getRefundFlaggedAt()).isNull();
        verifyNoInteractions(notifier);
    }

    // ---- web view page ----

    @Test
    void webviewRendersTheHandoffPageForAPaidBookingWithAValidSignature() {
        PageOutput out = service.renderWebview(new WebviewInput(TXN, signer.signWebview(TXN, NONCE)));

        assertThat(out.status()).isEqualTo(HttpStatus.OK);
        assertThat(out.csp()).contains("form-action https://irctc.test;").contains("default-src 'none'");
        assertThat(out.body()).contains("action=\"https://irctc.test/wsap/login\"");
        assertThat(out.body()).contains("name=\"wsloginId\" value=\"irctcuser\"");
        assertThat(out.body()).contains("value=\"https://svc.test/api/v1/train/public/bookings/" + TXN + "/return?sig="
                + signer.signReturn(TXN, NONCE) + "\"");
        String nonce = out.csp().replaceAll(".*script-src 'nonce-([^']+)'.*", "$1");
        assertThat(out.body()).contains("<script nonce=\"" + nonce + "\">");
    }

    @Test
    void webviewEscapesBookingValuesInTheHtml() {
        booking.setTrainNo("1\"><script>alert(1)</script>");
        booking.setIrctcUserLogin("lo\"><img src=x>");

        PageOutput out = service.renderWebview(new WebviewInput(TXN, signer.signWebview(TXN, NONCE)));

        assertThat(out.body()).doesNotContain("<script>alert(1)</script>").doesNotContain("<img src=x>");
        assertThat(out.body()).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
    }

    @Test
    void webviewRejectsBadSignaturesWithAGenericNotFound() {
        assertThat(service.renderWebview(new WebviewInput(TXN, "bad")).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.renderWebview(new WebviewInput(TXN, null)).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.renderWebview(new WebviewInput(TXN, signer.signReturn(TXN, NONCE))).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(service.renderWebview(new WebviewInput("a b", "x")).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void webviewRequiresPaymentAndAnUnusedLinkAndSkipsTicketedBookings() {
        String sig = signer.signWebview(TXN, NONCE);

        booking.setLocalPaymentStatus("PENDING");
        assertThat(service.renderWebview(new WebviewInput(TXN, sig)).status()).isEqualTo(HttpStatus.CONFLICT);

        booking.setLocalPaymentStatus("PAID");
        booking.setCallbackConsumedAt(OffsetDateTime.now());
        assertThat(service.renderWebview(new WebviewInput(TXN, sig)).status()).isEqualTo(HttpStatus.CONFLICT);

        booking.setCallbackConsumedAt(null);
        booking.setIrctcBookingStatus("SUCCESS");
        PageOutput done = service.renderWebview(new WebviewInput(TXN, sig));
        assertThat(done.status()).isEqualTo(HttpStatus.OK);
        assertThat(done.body()).contains("already confirmed").doesNotContain("<form");
    }
}
