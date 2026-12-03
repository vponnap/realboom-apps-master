package com.railcab.train.booking;

import com.railcab.train.common.money.Amounts;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.booking.TrainFareCalculator.FareQuote;
import com.railcab.train.booking.dto.AmountDetails;
import com.railcab.train.booking.dto.FareBreakdown;
import com.railcab.train.booking.dto.InitiateBookingResponse;
import com.railcab.train.booking.dto.PriceBreakdownItem;
import com.railcab.train.booking.dto.TrainBookingFareRequest;
import com.railcab.train.booking.dto.TrainBookingPaymentVerifyRequest;
import com.railcab.train.booking.dto.TrainBookingPaymentVerifyResponse;
import com.railcab.train.booking.dto.ValidateFareResponse;
import com.railcab.train.booking.dto.WebviewLinkResponse;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.payment.TrainPaymentGateway;
import com.railcab.train.payment.TrainPaymentGateway.GatewayPayment;
import com.railcab.train.payment.TrainPaymentGateway.PaymentOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Implements {@link TrainBookingUseCase}. No transaction is held across IRCTC or payment-gateway calls:
 * database work goes through the short transactions of {@link BookingWriter}.
 *
 * <p>Amounts are always recomputed here from IRCTC's answer ({@link TrainFareCalculator}); nothing
 * monetary is accepted from the client. Payment is only marked PAID after Razorpay itself confirms
 * the payment (stored order id, exact amount, INR, captured).
 */
@Service
public class TrainBookingService implements TrainBookingUseCase {

    private static final Logger log = LoggerFactory.getLogger(TrainBookingService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final IrctcAccountRepository accounts;
    private final TrainBookingRepository bookings;
    private final BookingWriter writer;
    private final IrctcFareEnquiry fareEnquiry;
    private final TrainFareCalculator calculator;
    private final TrainPaymentGateway gateway;
    private final BookingViewMapper viewMapper;
    private final BookingLinks links;
    private final BookingJson json;

    /**
     * @param accounts    IRCTC account port
     * @param bookings    booking port
     * @param writer      short DB transactions
     * @param fareEnquiry IRCTC fare enquiry
     * @param calculator  fare maths
     * @param gateway     payment gateway
     * @param viewMapper  list / detail views
     * @param links       signed link builder
     * @param json        JSON helper
     */
    public TrainBookingService(IrctcAccountRepository accounts, TrainBookingRepository bookings, BookingWriter writer,
                               IrctcFareEnquiry fareEnquiry, TrainFareCalculator calculator, TrainPaymentGateway gateway,
                               BookingViewMapper viewMapper, BookingLinks links, BookingJson json) {
        this.accounts = accounts;
        this.bookings = bookings;
        this.writer = writer;
        this.fareEnquiry = fareEnquiry;
        this.calculator = calculator;
        this.gateway = gateway;
        this.viewMapper = viewMapper;
        this.links = links;
        this.json = json;
    }

    // ---- validate-fare ----

    @Override
    public ValidateFareOutput validateFare(ValidateFareInput input) {
        TrainBookingFareRequest req = input.request();
        IrctcAccount account = activeAccount(input.userId());
        JsonNode result = fareEnquiry.enquire(req, account.getIrctcUserLogin(), "val_" + System.currentTimeMillis(), false,
                BookingConstants.VALIDATE_FARE_TIMEOUT, false);
        boolean insurance = Boolean.TRUE.equals(req.travelInsuranceOpted());
        FareQuote q = calculator.quote(result, req.jClass(), insurance, req.passengers().size());

        List<PriceBreakdownItem> lines = new ArrayList<>();
        lines.add(new PriceBreakdownItem("Ticket Fare", Amounts.of(q.totalFare())));
        if (q.cateringCharge().signum() > 0) {
            lines.add(new PriceBreakdownItem("Catering Charge", Amounts.of(q.cateringCharge()), true));
        }
        if (q.insuranceCharge().signum() > 0) {
            lines.add(new PriceBreakdownItem("Travel Insurance Premium (Incl. of GST)", Amounts.of(q.insuranceCharge())));
        }
        lines.add(new PriceBreakdownItem("IRCTC Convenience Fee (Incl. of GST)", Amounts.of(q.convenienceFee())));
        lines.add(new PriceBreakdownItem("Agent Service Charge", Amounts.of(q.agentServiceCharge())));
        lines.add(new PriceBreakdownItem("Payment Gateway Charges (Incl. of GST)", Amounts.of(q.pgCharges())));
        lines.add(new PriceBreakdownItem("Net Payable Amount", Amounts.of(q.paidAmount())));

        FareBreakdown breakdown = new FareBreakdown(Amounts.of(q.fare()), Amounts.of(q.baseFare()), Amounts.of(q.totalFare()),
                Amounts.of(q.tatkalFare()), Amounts.of(q.superfastCharge()), Amounts.of(q.fuelAmount()),
                Amounts.of(q.reservationCharge()), Amounts.of(q.cateringCharge()), Amounts.of(q.otherCharge()),
                Amounts.of(q.totalConcession()), Amounts.of(q.serviceTax()), Amounts.of(q.wpServiceCharge()),
                Amounts.of(q.wpServiceTax()), Amounts.of(q.travelInsuranceCharge()), Amounts.of(q.travelInsuranceServiceTax()));

        return new ValidateFareOutput(new ValidateFareResponse(Amounts.of(q.total()), Amounts.of(q.totalFare()),
                Amounts.of(q.convenienceFee()), Amounts.of(q.agentServiceCharge()), Amounts.of(q.paymentFee()),
                Amounts.of(q.paymentFeeGst()), q.paymentFeePct(), Amounts.of(q.paidAmount()),
                aadhaarRequiredForValidate(result), lines, q.chargesPercent(), Amounts.of(q.cancellationCharges()),
                Amounts.of(q.nonRefundableCharges()), Amounts.of(q.refundableAmount()), breakdown, json.toPlain(result)));
    }

    // ---- initiate ----

    @Override
    public InitiateOutput initiate(InitiateInput input) {
        String userId = input.userId();
        TrainBookingFareRequest req = input.request();
        String clientTxnId = (req.clientTransactionId() != null && !req.clientTransactionId().isBlank())
                ? req.clientTransactionId()
                : UUID.randomUUID().toString().replace("-", "").substring(0, 20); // IRCTC accepts 5-20 alphanumerics
        if (!BookingConstants.CLIENT_TXN_ID_PATTERN.matcher(clientTxnId).matches()) {
            throw new TrainException("Invalid clientTransactionId");
        }

        Optional<TrainBooking> existing = bookings.findByClientTxnId(clientTxnId);
        if (existing.isPresent()) {
            return new InitiateOutput(resume(existing.get(), userId));
        }

        IrctcAccount account = activeAccount(userId);
        LocalDate journeyDate = parseJourneyDate(req.journeyDate());
        JsonNode avl = fareEnquiry.enquire(req, account.getIrctcUserLogin(), clientTxnId, true,
                BookingConstants.INITIATE_FARE_TIMEOUT, true);
        boolean insurance = req.travelInsuranceOpted() != null ? req.travelInsuranceOpted() : true;
        FareQuote q = calculator.quote(avl, req.jClass(), insurance, req.passengers().size());
        if (q.paidAmount().signum() <= 0) {
            throw new TrainException("Fare could not be determined for this journey", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        TrainBooking booking = newBooking(userId, clientTxnId, account, req, journeyDate, avl, q);
        TrainBooking saved;
        try {
            saved = writer.insertPending(booking);
        } catch (DataIntegrityViolationException e) {
            // A parallel request with the same id won the race: behave as the idempotent replay.
            TrainBooking winner = bookings.findByClientTxnId(clientTxnId)
                    .orElseThrow(() -> TrainException.conflict("Transaction id already in use"));
            return new InitiateOutput(resume(winner, userId));
        }
        return new InitiateOutput(withOrder(saved, userId));
    }

    private InitiateBookingResponse resume(TrainBooking existing, String userId) {
        if (!userId.equals(existing.getUserId())) {
            throw TrainException.conflict("Transaction id already in use");
        }
        return withOrder(existing, userId);
    }

    /** Creates the payment order when the booking has none (outside any transaction), then builds the response. */
    private InitiateBookingResponse withOrder(TrainBooking booking, String userId) {
        TrainBooking current = booking;
        if (current.getRazorpayOrderId() == null && BookingConstants.PAYMENT_PENDING.equalsIgnoreCase(current.getLocalPaymentStatus())) {
            if (current.getPaidAmount() == null || current.getPaidAmount().signum() <= 0) {
                throw new TrainException("Booking has no payable amount", HttpStatus.UNPROCESSABLE_ENTITY);
            }
            Map<String, String> notes = new LinkedHashMap<>();
            notes.put("clientTxnId", current.getClientTxnId());
            notes.put("bookingId", String.valueOf(current.getId()));
            notes.put("userId", userId);
            PaymentOrder order;
            try {
                order = gateway.createOrder(current.getClientTxnId(), current.getPaidAmount(), notes);
            } catch (TrainException e) {
                log.warn("train.initiate.order_failed bookingId={}", current.getId());
                throw e;
            } catch (RuntimeException e) {
                log.warn("train.initiate.order_failed bookingId={} type={}", current.getId(), e.getClass().getSimpleName());
                throw new TrainException("Payment service unavailable, please retry", HttpStatus.BAD_GATEWAY);
            }
            current = writer.attachOrder(current.getId(), order.orderId(), userId);
        }
        JsonNode avl = json.parseOrNull(current.getAvlResponse());
        String cur = current.getTotalAmountCurrency();
        AmountDetails amounts = new AmountDetails(Amounts.of(zero(current.getTotalAmount()), cur),
                Amounts.of(zero(current.getTicketFare()), cur), Amounts.of(zero(current.getIrctcServiceCharge()), cur),
                Amounts.of(zero(current.getAgentServiceCharge()), cur), Amounts.of(zero(current.getPaymentFee()), cur),
                Amounts.of(zero(current.getPaymentFeeGst()), cur), zero(current.getPaymentFeePct()),
                Amounts.of(zero(current.getPaidAmount()), cur));
        return new InitiateBookingResponse(current.getId(), current.getClientTxnId(), current.getRazorpayOrderId(),
                gateway.publicKeyId(), avl != null && aadhaarRequiredForInitiate(avl), amounts, json.toPlain(avl));
    }

    private TrainBooking newBooking(String userId, String clientTxnId, IrctcAccount account, TrainBookingFareRequest req,
                                    LocalDate journeyDate, JsonNode avl, FareQuote q) {
        TrainBooking b = new TrainBooking();
        b.setUserId(userId);
        b.setClientTxnId(clientTxnId);
        b.setIrctcUserLogin(account.getIrctcUserLogin());
        b.setTrainNo(req.trainNo());
        b.setTrainName(req.trainName());
        b.setJourneyDate(journeyDate);
        b.setFromStn(req.fromStn().toUpperCase(Locale.ROOT));
        b.setToStn(req.toStn().toUpperCase(Locale.ROOT));
        b.setJClass(req.jClass().toUpperCase(Locale.ROOT));
        b.setJQuota(req.jQuota().toUpperCase(Locale.ROOT));
        b.setBoardingPoint((req.boardingPoint() != null ? req.boardingPoint() : req.fromStn()).toUpperCase(Locale.ROOT));
        b.setTotalAmount(nullIfZero(q.total()));
        b.setTicketFare(nullIfZero(q.totalFare()));
        b.setIrctcServiceCharge(nullIfZero(q.convenienceFee()));
        b.setCateringCharge(nullIfZero(q.cateringCharge()));
        b.setAgentServiceCharge(nullIfZero(q.agentServiceCharge()));
        b.setPaymentFee(q.paymentFee());
        b.setPaymentFeeGst(q.paymentFeeGst());
        b.setPaymentFeePct(q.paymentFeePct());
        b.setPaidAmount(q.paidAmount());
        b.setPassengers(json.write(req.passengers()));
        b.setInfantList(req.infantList() != null && !req.infantList().isEmpty() ? json.write(req.infantList()) : null);
        b.setContactMobile(req.mobileNumber());
        b.setContactEmail(req.contactEmail());
        b.setGstDetails(req.gstDetails() != null ? req.gstDetails().toString() : null);
        b.setAvlResponse(avl.toString());
        b.setIrctcBookingStatus(BookingConstants.IRCTC_PENDING);
        b.setLocalPaymentStatus(BookingConstants.PAYMENT_PENDING);
        b.setCallbackNonce(newNonce());
        b.setCreatedBy(userId);
        b.setUpdatedBy(userId);
        return b;
    }

    // ---- payment verify ----

    @Override
    public VerifyPaymentOutput verifyPayment(VerifyPaymentInput input) {
        TrainBookingPaymentVerifyRequest req = input.request();
        TrainBooking booking = findOwned(input.userId(), input.bookingRef());
        String paymentId = req.razorpayPaymentId().trim();
        String signature = req.razorpaySignature().trim();
        TrainBookingPaymentVerifyResponse ok = new TrainBookingPaymentVerifyResponse(booking.getClientTxnId(), BookingConstants.PAYMENT_PAID);

        if (BookingConstants.PAYMENT_PAID.equalsIgnoreCase(booking.getLocalPaymentStatus())) {
            if (paymentId.equals(booking.getRazorpayPaymentId())) {
                return new VerifyPaymentOutput(ok);
            }
            throw TrainException.conflict("Payment already recorded");
        }
        if (!BookingConstants.PAYMENT_PENDING.equalsIgnoreCase(booking.getLocalPaymentStatus())) {
            throw TrainException.conflict("Booking cannot accept a payment");
        }
        String storedOrderId = booking.getRazorpayOrderId();
        if (storedOrderId == null || booking.getPaidAmount() == null) {
            throw TrainException.conflict("No payment order exists for this booking");
        }

        if (!gateway.verifyCheckoutSignature(storedOrderId, paymentId, signature)) {
            log.warn("train.payment.verify_rejected bookingId={} reason=signature", booking.getId());
            throw new TrainException(BookingConstants.MSG_PAYMENT_NOT_VERIFIED, HttpStatus.BAD_REQUEST);
        }
        GatewayPayment payment = gateway.fetchPayment(paymentId);
        if (payment == null || !storedOrderId.equals(payment.orderId())) {
            log.warn("train.payment.verify_rejected bookingId={} reason=order", booking.getId());
            throw new TrainException(BookingConstants.MSG_PAYMENT_NOT_VERIFIED, HttpStatus.BAD_REQUEST);
        }
        if (payment.amount() == null || payment.amount().compareTo(booking.getPaidAmount()) != 0) {
            log.warn("train.payment.verify_rejected bookingId={} reason=amount", booking.getId());
            throw new TrainException(BookingConstants.MSG_PAYMENT_NOT_VERIFIED, HttpStatus.BAD_REQUEST);
        }
        if (!BookingConstants.CURRENCY_INR.equalsIgnoreCase(payment.currency())) {
            log.warn("train.payment.verify_rejected bookingId={} reason=currency", booking.getId());
            throw new TrainException(BookingConstants.MSG_PAYMENT_NOT_VERIFIED, HttpStatus.BAD_REQUEST);
        }
        if (!payment.captured()) {
            log.warn("train.payment.verify_rejected bookingId={} reason=not_captured", booking.getId());
            throw TrainException.conflict("Payment has not been captured yet");
        }
        Optional<TrainBooking> clash = bookings.findByRazorpayPaymentId(paymentId);
        if (clash.isPresent() && !clash.get().getId().equals(booking.getId())) {
            log.warn("train.payment.verify_rejected bookingId={} reason=duplicate_payment", booking.getId());
            throw TrainException.conflict("Payment already used");
        }

        try {
            writer.markPaid(booking.getId(), paymentId, OffsetDateTime.now(), input.userId());
        } catch (DataIntegrityViolationException e) {
            log.warn("train.payment.verify_rejected bookingId={} reason=duplicate_payment_constraint", booking.getId());
            throw TrainException.conflict("Payment already used");
        } catch (OptimisticLockingFailureException e) {
            TrainBooking reloaded = bookings.findById(booking.getId()).orElseThrow(() -> TrainException.notFound("Booking not found"));
            if (BookingConstants.PAYMENT_PAID.equalsIgnoreCase(reloaded.getLocalPaymentStatus())
                    && paymentId.equals(reloaded.getRazorpayPaymentId())) {
                return new VerifyPaymentOutput(ok);
            }
            throw TrainException.conflict("Booking was modified, please retry");
        }
        log.info("train.payment.verified bookingId={}", booking.getId());
        return new VerifyPaymentOutput(ok);
    }

    // ---- web view link ----

    @Override
    public WebviewLinkOutput webviewLink(WebviewLinkInput input) {
        TrainBooking b = findOwned(input.userId(), input.bookingRef());
        if (!BookingConstants.PAYMENT_PAID.equalsIgnoreCase(b.getLocalPaymentStatus())) {
            throw TrainException.conflict("Payment has not been completed");
        }
        if (BookingConstants.IRCTC_SUCCESS.equalsIgnoreCase(b.getIrctcBookingStatus()) || b.getPnr() != null) {
            throw TrainException.conflict("Ticket already issued");
        }
        if (b.getCallbackNonce() == null || b.getCallbackConsumedAt() != null) {
            throw TrainException.conflict("Booking link is no longer available");
        }
        return new WebviewLinkOutput(new WebviewLinkResponse(links.webviewUrl(b.getClientTxnId(), b.getCallbackNonce())));
    }

    // ---- list / detail ----

    @Override
    public ListOutput list(ListInput input) {
        int size = Math.min(BookingConstants.MAX_PAGE_SIZE, Math.max(1, input.size()));
        int page = Math.max(0, input.page());
        LocalDate today = LocalDate.now(BookingConstants.IST);
        String tab = input.tab() == null ? BookingConstants.TAB_UPCOMING : input.tab().toLowerCase(Locale.ROOT);
        List<TrainBooking> rows;
        if (BookingConstants.TAB_PAST.equals(tab)) {
            rows = bookings.findPastForUser(input.userId(), today, BookingConstants.PAST_EXCLUDED_STATUSES, page, size);
        } else if (BookingConstants.TAB_CANCELED.equals(tab)) {
            rows = bookings.findCanceledForUser(input.userId(), BookingConstants.CANCELED_STATUSES, page, size);
        } else {
            rows = bookings.findUpcomingForUser(input.userId(), today, BookingConstants.UPCOMING_EXCLUDED_STATUSES, page, size);
        }
        Map<String, String> names = viewMapper.stationNames();
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (TrainBooking b : rows) {
            items.add(viewMapper.listItem(b, names));
        }
        return new ListOutput(items);
    }

    @Override
    public DetailOutput detail(DetailInput input) {
        return new DetailOutput(viewMapper.detail(findOwned(input.userId(), input.bookingRef())));
    }

    // ---- helpers ----

    /**
     * Loads a booking by numeric id or client transaction id, restricted to its owner; anything else is a 404
     * so ownership is never revealed.
     */
    TrainBooking findOwned(String userId, String ref) {
        Optional<TrainBooking> found = Optional.empty();
        if (ref != null && BookingConstants.NUMERIC_ID_PATTERN.matcher(ref).matches()) {
            found = bookings.findById(Long.parseLong(ref)).filter(b -> userId.equals(b.getUserId()));
        }
        if (found.isEmpty() && ref != null && BookingConstants.CLIENT_TXN_ID_PATTERN.matcher(ref).matches()) {
            found = bookings.findByClientTxnIdAndUserId(ref, userId);
        }
        return found.orElseThrow(() -> TrainException.notFound("Booking not found"));
    }

    private IrctcAccount activeAccount(String userId) {
        return accounts.findFirstByUserIdAndStatus(userId, "ACTIVE")
                .orElseThrow(() -> new TrainException("No IRCTC account linked. Please add one first."));
    }

    private static LocalDate parseJourneyDate(String journeyDate) {
        LocalDate date = LocalDate.parse(IrctcFareEnquiry.normalizedDate(journeyDate), DateTimeFormatter.BASIC_ISO_DATE);
        if (date.isBefore(LocalDate.now(BookingConstants.IST))) {
            throw new TrainException("Journey date is in the past");
        }
        return date;
    }

    static String newNonce() {
        byte[] bytes = new byte[BookingConstants.CALLBACK_NONCE_BYTES];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static boolean aadhaarRequiredForValidate(JsonNode result) {
        JsonNode otpFlag = result.get("otpAuthenticationFlag");
        String flag = (otpFlag == null || otpFlag.isNull()) ? "0" : otpFlag.asText();
        return isTrue(result.get("aadhaarOTPBasedBooking")) || "1".equals(flag);
    }

    private static boolean aadhaarRequiredForInitiate(JsonNode avl) {
        JsonNode otpFlag = avl.get("otpAuthenticationFlag");
        boolean flagTrue = otpFlag != null && ((otpFlag.isBoolean() && otpFlag.asBoolean()) || "1".equals(otpFlag.asText("")));
        return isTrue(avl.get("aadhaarOTPBasedBooking")) || flagTrue;
    }

    private static boolean isTrue(JsonNode n) {
        return n != null && ((n.isBoolean() && n.asBoolean()) || "true".equalsIgnoreCase(n.asText("")));
    }

    private static BigDecimal zero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2) : v;
    }

    private static BigDecimal nullIfZero(BigDecimal v) {
        return v == null || v.signum() == 0 ? null : v;
    }
}
