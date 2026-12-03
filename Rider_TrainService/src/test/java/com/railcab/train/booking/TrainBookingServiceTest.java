package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.booking.TrainBookingUseCase.InitiateInput;
import com.railcab.train.booking.TrainBookingUseCase.VerifyPaymentInput;
import com.railcab.train.booking.TrainBookingUseCase.WebviewLinkInput;
import com.railcab.train.booking.dto.InitiateBookingResponse;
import com.railcab.train.booking.dto.PassengerInputDto;
import com.railcab.train.booking.dto.TrainBookingFareRequest;
import com.railcab.train.booking.dto.TrainBookingPaymentVerifyRequest;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.payment.TrainPaymentGateway;
import com.railcab.train.payment.TrainPaymentGateway.GatewayPayment;
import com.railcab.train.payment.TrainPaymentGateway.PaymentOrder;
import com.railcab.train.station.StationDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TrainBookingServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String USER = "user-1";
    private static final String TXN = "TXN12345678";
    private static final String AVL = """
            {"fare":"1011.8","totalFare":"1000","wpServiceCharge":"10","wpServiceTax":"1.8","totalCollectibleAmount":"1011.80"}""";

    private TrainBookingRepository repo;
    private IrctcAccountRepository accounts;
    private IrctcFareEnquiry fareEnquiry;
    private TrainPaymentGateway gateway;
    private CallbackSigner signer;
    private TrainBookingService service;

    @BeforeEach
    void setUp() throws Exception {
        repo = mock(TrainBookingRepository.class);
        accounts = mock(IrctcAccountRepository.class);
        fareEnquiry = mock(IrctcFareEnquiry.class);
        gateway = mock(TrainPaymentGateway.class);
        TrainClassCommissionRepository commissions = mock(TrainClassCommissionRepository.class);
        when(commissions.findByClassCode(anyString())).thenReturn(Optional.empty());

        IrctcAccount account = new IrctcAccount();
        account.setUserId(USER);
        account.setIrctcUserLogin("irctcuser");
        when(accounts.findFirstByUserIdAndStatus(USER, "ACTIVE")).thenReturn(Optional.of(account));

        JsonNode avl = MAPPER.readTree(AVL);
        when(fareEnquiry.enquire(any(), eq("irctcuser"), anyString(), anyBoolean(), any(), anyBoolean())).thenReturn(avl);

        Map<Long, TrainBooking> store = new HashMap<>();
        when(repo.saveAndFlush(any())).thenAnswer(inv -> {
            TrainBooking b = inv.getArgument(0);
            if (b.getId() == null) {
                b.setId(1L);
            }
            store.put(b.getId(), b);
            return b;
        });
        when(repo.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<Long>getArgument(0))));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(gateway.publicKeyId()).thenReturn("rzp_test_key");

        TrainFareCalculator calculator = new TrainFareCalculator(commissions, new BigDecimal("2.0"), new BigDecimal("18"),
                new BigDecimal("20"), BigDecimal.ZERO);
        BookingJson json = new BookingJson(MAPPER);
        signer = new CallbackSigner("a-long-test-secret-value-0123456789");
        BookingLinks links = new BookingLinks(signer, "https://svc.test/");
        BookingViewMapper viewMapper = new BookingViewMapper(json, mock(StationDirectory.class));
        service = new TrainBookingService(accounts, repo, new BookingWriter(repo), fareEnquiry, calculator, gateway,
                viewMapper, links, json);
    }

    // ---- helpers ----

    private static TrainBookingFareRequest request(String clientTxnId) {
        PassengerInputDto p = new PassengerInputDto("Asha Rao", 30, "F", null, null, null, null, null, null, null,
                null, null, null, null, null, null);
        return new TrainBookingFareRequest("12951", "Mumbai Rajdhani", LocalDate.now().plusDays(10).toString(), "NDLS", "BCT",
                "3A", "GN", "9876543210", "a@b.c", List.of(p), null, null, clientTxnId, null, null, null, null, null,
                null, null, null, null);
    }

    private static TrainBooking pendingBooking(long id, String user, String orderId) {
        TrainBooking b = new TrainBooking();
        b.setId(id);
        b.setUserId(user);
        b.setClientTxnId(TXN);
        b.setIrctcUserLogin("irctcuser");
        b.setTrainNo("12951");
        b.setJClass("3A");
        b.setFromStn("NDLS");
        b.setToStn("BCT");
        b.setPaidAmount(new BigDecimal("1055.68"));
        b.setTotalAmount(new BigDecimal("1011.80"));
        b.setLocalPaymentStatus("PENDING");
        b.setIrctcBookingStatus("PENDING");
        b.setRazorpayOrderId(orderId);
        b.setCallbackNonce("n".repeat(64));
        b.setAvlResponse(AVL);
        return b;
    }

    private static GatewayPayment payment(String orderId, String amount, String currency, boolean captured) {
        return new GatewayPayment("pay_1", orderId, new BigDecimal(amount), currency, captured ? "captured" : "authorized",
                captured, "upi");
    }

    private void stubOwned(TrainBooking b) {
        when(repo.findById(b.getId())).thenReturn(Optional.of(b));
        when(repo.findByClientTxnIdAndUserId(b.getClientTxnId(), b.getUserId())).thenReturn(Optional.of(b));
    }

    private static VerifyPaymentInput verifyInput(String ref) {
        return new VerifyPaymentInput(USER, ref, new TrainBookingPaymentVerifyRequest("order_EVIL", "pay_1", "sig"));
    }

    private static void assertStatus(Throwable t, int status) {
        assertThat(t).isInstanceOf(TrainException.class);
        assertThat(((TrainException) t).getStatus().value()).isEqualTo(status);
    }

    // ---- initiate ----

    @Test
    void initiatePersistsPendingBookingThenCreatesOrderThenStoresOrderId() {
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.empty());
        when(gateway.createOrder(eq(TXN), any(), anyMap())).thenReturn(new PaymentOrder("order_1", new BigDecimal("1055.68"), "INR", "created"));
        ArgumentCaptor<TrainBooking> saved = ArgumentCaptor.forClass(TrainBooking.class);

        InitiateBookingResponse r = service.initiate(new InitiateInput(USER, request(TXN))).booking();

        InOrder order = inOrder(repo, gateway);
        order.verify(repo).saveAndFlush(saved.capture());
        order.verify(gateway).createOrder(eq(TXN), eq(new BigDecimal("1055.68")), anyMap());
        TrainBooking b = saved.getValue();
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PENDING");
        assertThat(b.getIrctcBookingStatus()).isEqualTo("PENDING");
        assertThat(b.getUserId()).isEqualTo(USER);
        assertThat(b.getCreatedBy()).isEqualTo(USER);
        assertThat(b.getCallbackNonce()).matches("^[0-9a-f]{64}$");
        assertThat(b.getPaidAmount()).isEqualByComparingTo("1055.68");
        assertThat(b.getJClass()).isEqualTo("3A");
        assertThat(r.razorpayOrderId()).isEqualTo("order_1");
        assertThat(r.razorpayKeyId()).isEqualTo("rzp_test_key");
        assertThat(r.clientTransactionId()).isEqualTo(TXN);
        assertThat(r.bookingId()).isEqualTo(1L);
        assertThat(r.amountDetails().paidAmount().value()).isEqualByComparingTo("1055.68");
        assertThat(r.amountDetails().agentServiceCharge().value()).isEqualByComparingTo("20.00");
        assertThat(b.getRazorpayOrderId()).isEqualTo("order_1");
    }

    @Test
    void initiateGeneratesAnIdWhenAbsent() {
        when(repo.findByClientTxnId(anyString())).thenReturn(Optional.empty());
        when(gateway.createOrder(anyString(), any(), anyMap())).thenReturn(new PaymentOrder("order_1", BigDecimal.TEN, "INR", "created"));

        InitiateBookingResponse r = service.initiate(new InitiateInput(USER, request(null))).booking();

        assertThat(r.clientTransactionId()).matches(BookingConstants.CLIENT_TXN_ID_PATTERN.pattern());
        assertThat(r.clientTransactionId()).hasSize(20);
    }

    @Test
    void initiateRejectsMalformedClientTransactionId() {
        assertThatThrownBy(() -> service.initiate(new InitiateInput(USER, request("bad id!"))))
                .satisfies(t -> assertStatus(t, 400));
        verifyNoInteractions(gateway);
    }

    @Test
    void initiateIsIdempotentForTheSameUserAndDoesNotRecreateIrctcCallOrOrder() {
        TrainBooking existing = pendingBooking(7, USER, "order_1");
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.of(existing));

        InitiateBookingResponse r = service.initiate(new InitiateInput(USER, request(TXN))).booking();

        assertThat(r.bookingId()).isEqualTo(7L);
        assertThat(r.razorpayOrderId()).isEqualTo("order_1");
        verify(gateway, never()).createOrder(anyString(), any(), anyMap());
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(fareEnquiry);
    }

    @Test
    void initiateWithAnExistingBookingThatHasNoOrderCreatesTheOrder() {
        TrainBooking existing = pendingBooking(7, USER, null);
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.of(existing));
        when(repo.findById(7L)).thenReturn(Optional.of(existing));
        when(gateway.createOrder(eq(TXN), eq(new BigDecimal("1055.68")), anyMap()))
                .thenReturn(new PaymentOrder("order_9", new BigDecimal("1055.68"), "INR", "created"));

        InitiateBookingResponse r = service.initiate(new InitiateInput(USER, request(TXN))).booking();

        assertThat(r.razorpayOrderId()).isEqualTo("order_9");
        assertThat(existing.getRazorpayOrderId()).isEqualTo("order_9");
        verify(gateway, times(1)).createOrder(anyString(), any(), anyMap());
        verifyNoInteractions(fareEnquiry);
    }

    @Test
    void initiateWithAnotherUsersClientTransactionIdIsAConflictAndTouchesNothing() {
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.of(pendingBooking(7, "someone-else", "order_1")));

        assertThatThrownBy(() -> service.initiate(new InitiateInput(USER, request(TXN))))
                .satisfies(t -> assertStatus(t, 409));
        verifyNoInteractions(gateway);
        verifyNoInteractions(fareEnquiry);
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void orderFailureReturns502LeavesBookingPersistedAndTheNextInitiateRetriesTheOrder() {
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.empty());
        when(gateway.createOrder(anyString(), any(), anyMap()))
                .thenThrow(new TrainException("Payment service unavailable, please retry", org.springframework.http.HttpStatus.BAD_GATEWAY));
        ArgumentCaptor<TrainBooking> saved = ArgumentCaptor.forClass(TrainBooking.class);

        assertThatThrownBy(() -> service.initiate(new InitiateInput(USER, request(TXN)))).satisfies(t -> assertStatus(t, 502));
        verify(repo).saveAndFlush(saved.capture());
        TrainBooking persisted = saved.getValue();
        assertThat(persisted.getRazorpayOrderId()).isNull();
        assertThat(persisted.getLocalPaymentStatus()).isEqualTo("PENDING");

        // Retry: the booking exists, has no order, so only the order is created.
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.of(persisted));
        when(repo.findById(1L)).thenReturn(Optional.of(persisted));
        doReturn(new PaymentOrder("order_2", new BigDecimal("1055.68"), "INR", "created"))
                .when(gateway).createOrder(anyString(), any(), anyMap());

        InitiateBookingResponse r = service.initiate(new InitiateInput(USER, request(TXN))).booking();
        assertThat(r.razorpayOrderId()).isEqualTo("order_2");
        verify(fareEnquiry, times(1)).enquire(any(), anyString(), anyString(), anyBoolean(), any(), anyBoolean());
    }

    @Test
    void initiateRaceOnTheUniqueClientTxnIdResolvesToTheWinner() {
        TrainBooking winner = pendingBooking(3, USER, "order_1");
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.empty(), Optional.of(winner));
        doThrow(new DataIntegrityViolationException("uk_train_bookings_client_txn_id")).when(repo).saveAndFlush(any());

        InitiateBookingResponse r = service.initiate(new InitiateInput(USER, request(TXN))).booking();

        assertThat(r.bookingId()).isEqualTo(3L);
        verify(gateway, never()).createOrder(anyString(), any(), anyMap());
    }

    @Test
    void initiateRaceLostToAnotherUserIsAConflict() {
        when(repo.findByClientTxnId(TXN)).thenReturn(Optional.empty(), Optional.of(pendingBooking(3, "other", "order_1")));
        doThrow(new DataIntegrityViolationException("dup")).when(repo).saveAndFlush(any());

        assertThatThrownBy(() -> service.initiate(new InitiateInput(USER, request(TXN)))).satisfies(t -> assertStatus(t, 409));
    }

    // ---- payment verify ----

    @Test
    void verifyHappyPathUsesTheStoredOrderIdAndMarksPaid() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature("order_1", "pay_1", "sig")).thenReturn(true);
        when(gateway.fetchPayment("pay_1")).thenReturn(payment("order_1", "1055.68", "INR", true));
        when(repo.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.empty());

        var out = service.verifyPayment(verifyInput("5")).result();

        assertThat(out.paymentStatus()).isEqualTo("PAID");
        assertThat(out.clientTransactionId()).isEqualTo(TXN);
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PAID");
        assertThat(b.getRazorpayPaymentId()).isEqualTo("pay_1");
        assertThat(b.getPaymentVerifiedAt()).isNotNull();
        verify(gateway).verifyCheckoutSignature(eq("order_1"), eq("pay_1"), eq("sig"));
        verify(gateway, never()).verifyCheckoutSignature(eq("order_EVIL"), anyString(), anyString());
    }

    @Test
    void verifyAcceptsTheClientTransactionIdAsReferenceAndAnAmountWithExtraScale() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature("order_1", "pay_1", "sig")).thenReturn(true);
        when(gateway.fetchPayment("pay_1")).thenReturn(payment("order_1", "1055.680", "inr", true));

        assertThat(service.verifyPayment(verifyInput(TXN)).result().paymentStatus()).isEqualTo("PAID");
    }

    @Test
    void verifyRejectsABadSignatureWithoutAskingTheGatewayForThePayment() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature(anyString(), anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> assertStatus(t, 400));
        verify(gateway, never()).fetchPayment(anyString());
        verify(repo, never()).saveAndFlush(any());
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PENDING");
    }

    @Test
    void verifyRejectsAPaymentForAnotherOrder() {
        assertRejected(payment("order_OTHER", "1055.68", "INR", true), 400);
    }

    @Test
    void verifyRejectsAWrongAmount() {
        assertRejected(payment("order_1", "1055.67", "INR", true), 400);
        assertRejected(payment("order_1", "1.00", "INR", true), 400);
    }

    @Test
    void verifyRejectsAWrongCurrency() {
        assertRejected(payment("order_1", "1055.68", "USD", true), 400);
    }

    @Test
    void verifyRejectsAPaymentThatIsNotCaptured() {
        assertRejected(payment("order_1", "1055.68", "INR", false), 409);
    }

    private void assertRejected(GatewayPayment gatewayPayment, int expectedStatus) {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature("order_1", "pay_1", "sig")).thenReturn(true);
        when(gateway.fetchPayment("pay_1")).thenReturn(gatewayPayment);

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> {
            assertStatus(t, expectedStatus);
            // generic message: nothing from the gateway is echoed
            assertThat(t.getMessage()).doesNotContain("order_").doesNotContain("1055");
        });
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PENDING");
        assertThat(b.getRazorpayPaymentId()).isNull();
    }

    @Test
    void verifyRejectsAPaymentIdAlreadyUsedByAnotherBooking() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature("order_1", "pay_1", "sig")).thenReturn(true);
        when(gateway.fetchPayment("pay_1")).thenReturn(payment("order_1", "1055.68", "INR", true));
        when(repo.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.of(pendingBooking(9, "another", "order_9")));

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> assertStatus(t, 409));
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PENDING");
    }

    @Test
    void verifyMapsAUniqueConstraintViolationOnThePaymentIdToConflict() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature("order_1", "pay_1", "sig")).thenReturn(true);
        when(gateway.fetchPayment("pay_1")).thenReturn(payment("order_1", "1055.68", "INR", true));
        when(repo.findByRazorpayPaymentId("pay_1")).thenReturn(Optional.empty());
        doThrow(new DataIntegrityViolationException("uk_train_bookings_razorpay_payment_id")).when(repo).saveAndFlush(any());

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> assertStatus(t, 409));
    }

    @Test
    void verifyIsIdempotentForTheSamePaymentIdOnAnAlreadyPaidBooking() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        b.setLocalPaymentStatus("PAID");
        b.setRazorpayPaymentId("pay_1");
        stubOwned(b);

        var out = service.verifyPayment(verifyInput("5")).result();

        assertThat(out.paymentStatus()).isEqualTo("PAID");
        verifyNoInteractions(gateway);
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void verifyWithADifferentPaymentIdOnAnAlreadyPaidBookingIsAConflict() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        b.setLocalPaymentStatus("PAID");
        b.setRazorpayPaymentId("pay_OLD");
        stubOwned(b);

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> assertStatus(t, 409));
        assertThat(b.getRazorpayPaymentId()).isEqualTo("pay_OLD");
    }

    @Test
    void verifyOnAnotherUsersBookingIs404() {
        TrainBooking b = pendingBooking(5, "someone-else", "order_1");
        when(repo.findById(5L)).thenReturn(Optional.of(b));
        when(repo.findByClientTxnIdAndUserId(TXN, USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> assertStatus(t, 404));
        assertThatThrownBy(() -> service.verifyPayment(verifyInput(TXN))).satisfies(t -> assertStatus(t, 404));
        verifyNoInteractions(gateway);
    }

    @Test
    void verifyWhenTheGatewayCannotBeReachedSurfacesTheBadGateway() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        stubOwned(b);
        when(gateway.verifyCheckoutSignature("order_1", "pay_1", "sig")).thenReturn(true);
        when(gateway.fetchPayment("pay_1")).thenThrow(new TrainException("Payment service unavailable, please retry",
                org.springframework.http.HttpStatus.BAD_GATEWAY));

        assertThatThrownBy(() -> service.verifyPayment(verifyInput("5"))).satisfies(t -> assertStatus(t, 502));
        assertThat(b.getLocalPaymentStatus()).isEqualTo("PENDING");
    }

    // ---- web view link ----

    @Test
    void webviewLinkIsSignedForAPaidUnticketedBooking() {
        TrainBooking b = pendingBooking(5, USER, "order_1");
        b.setLocalPaymentStatus("PAID");
        stubOwned(b);

        String url = service.webviewLink(new WebviewLinkInput(USER, "5")).link().url();

        String sig = signer.signWebview(TXN, b.getCallbackNonce());
        assertThat(url).isEqualTo("https://svc.test/api/v1/train/public/bookings/" + TXN + "/webview?sig=" + sig);
    }

    @Test
    void webviewLinkRequiresPaymentAndNoTicketAndAnUnusedLink() {
        TrainBooking unpaid = pendingBooking(5, USER, "order_1");
        stubOwned(unpaid);
        assertThatThrownBy(() -> service.webviewLink(new WebviewLinkInput(USER, "5"))).satisfies(t -> assertStatus(t, 409));

        unpaid.setLocalPaymentStatus("PAID");
        unpaid.setPnr("1234567890");
        assertThatThrownBy(() -> service.webviewLink(new WebviewLinkInput(USER, "5"))).satisfies(t -> assertStatus(t, 409));

        unpaid.setPnr(null);
        unpaid.setCallbackConsumedAt(java.time.OffsetDateTime.now());
        assertThatThrownBy(() -> service.webviewLink(new WebviewLinkInput(USER, "5"))).satisfies(t -> assertStatus(t, 409));
    }

    @Test
    void webviewLinkForAnotherUsersBookingIs404() {
        TrainBooking b = pendingBooking(5, "someone-else", "order_1");
        b.setLocalPaymentStatus("PAID");
        when(repo.findById(5L)).thenReturn(Optional.of(b));

        assertThatThrownBy(() -> service.webviewLink(new WebviewLinkInput(USER, "5"))).satisfies(t -> assertStatus(t, 404));
    }

    // ---- validate fare ----

    @Test
    void validateFareReturnsServerComputedAmountsAndBreakdown() {
        var fare = service.validateFare(new TrainBookingUseCase.ValidateFareInput(USER, request(null))).fare();

        assertThat(fare.paidAmount().value()).isEqualByComparingTo("1055.68");
        assertThat(fare.ticketFare().value()).isEqualByComparingTo("1000.00");
        assertThat(fare.irctcConvenienceFee().value()).isEqualByComparingTo("11.80");
        assertThat(fare.priceBreakdown()).extracting(i -> i.label()).contains("Ticket Fare", "Net Payable Amount");
        assertThat(fare.priceBreakdown().get(fare.priceBreakdown().size() - 1).price().value()).isEqualByComparingTo("1055.68");
        assertThat(fare.raw()).isInstanceOf(Map.class);
    }

    @Test
    void validateFareRequiresALinkedIrctcAccount() {
        when(accounts.findFirstByUserIdAndStatus("nobody", "ACTIVE")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.validateFare(new TrainBookingUseCase.ValidateFareInput("nobody", request(null))))
                .satisfies(t -> assertStatus(t, 400));
    }
}
