package com.railcab.train.cancellation;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.common.money.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.cancellation.CancellationCharges.PassengerCharge;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.dto.CancellationChargesRequest;
import com.railcab.train.common.TrainException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.railcab.train.cancellation.CancellationCharges.money;
import static com.railcab.train.cancellation.CancellationConstants.*;
import static com.railcab.train.cancellation.CancellationJson.firstNonBlank;
import static com.railcab.train.cancellation.CancellationJson.num;
import static com.railcab.train.cancellation.CancellationJson.text;

/**
 * Cancellation charge enquiries: either priced from a stored booking (live mode) or estimated from fare
 * fields supplied by the client (estimate mode). No IRCTC call and no write, so no transaction is needed
 * beyond the single booking read. The maths lives in {@link CancellationCharges}.
 */
@Service
public class CancellationChargesService {

    private final CancellationStore store;
    private final Clock clock;

    /**
     * Creates the service with the application clock (system UTC when none is defined).
     *
     * @param store         booking access
     * @param clockProvider optional clock bean
     */
    @Autowired
    public CancellationChargesService(CancellationStore store, ObjectProvider<Clock> clockProvider) {
        this(store, clockProvider.getIfAvailable(Clock::systemUTC));
    }

    /** Test seam with a fixed clock. */
    CancellationChargesService(CancellationStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /**
     * Prices a cancellation.
     *
     * @param userId  caller
     * @param request the enquiry
     * @return the charges
     */
    public LifecycleOutput charges(String userId, CancellationChargesRequest request) {
        boolean live = request.psgnToken() != null && (request.bookingId() != null
                || (request.clientTransactionId() != null && !request.clientTransactionId().isBlank()));
        Map<String, Object> data = live ? live(userId, request) : estimate(request);
        return new LifecycleOutput(true, "Cancellation charges calculated", data);
    }

    /**
     * Prices the cancellation of a live booking for an admin: the booking is loaded by id with no owner check.
     * The caller must already be authorised by the gateway privilege.
     *
     * @param bookingId the booking
     * @param psgnToken six Y/N flags selecting the passengers
     * @return the charges
     * @throws TrainException 404 when the booking does not exist, 400 for a bad token
     */
    public LifecycleOutput chargesForAdmin(Long bookingId, String psgnToken) {
        if (psgnToken == null || !PSGN_TOKEN_PATTERN.matcher(psgnToken).matches()) {
            throw new TrainException("psgnToken must be exactly 6 characters of 'Y' or 'N'");
        }
        CancellationChargesRequest request = new CancellationChargesRequest(bookingId, null, psgnToken, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null);
        return new LifecycleOutput(true, "Cancellation charges calculated", live(null, request));
    }

    /** @param userId the owner to scope the lookup to, or null for an admin lookup by booking id */
    private Map<String, Object> live(String userId, CancellationChargesRequest r) {
        String psgnToken = r.psgnToken();
        if (!PSGN_TOKEN_PATTERN.matcher(psgnToken).matches()) {
            throw new TrainException("psgnToken must be exactly 6 characters of 'Y' or 'N'");
        }
        TrainBooking booking = userId == null
                ? store.loadAny(r.bookingId())
                : r.bookingId() != null
                ? store.loadOwned(r.bookingId(), userId)
                : store.loadOwnedByClientTxnId(r.clientTransactionId(), userId);
        if (booking.getBookingResponse() == null) {
            throw new TrainException("Booking has no IRCTC confirmation yet; cannot fetch cancellation charges");
        }
        JsonNode br = CancellationJson.parse(booking.getBookingResponse());
        JsonNode passengerList = CancellationJson.passengers(br);
        if (passengerList == null || passengerList.isEmpty()) {
            throw new TrainException("No passenger details found on booking; cannot compute cancellation charges");
        }
        ZonedDateTime departure = departure(booking.getJourneyDate(), text(br, "departureTime"));
        if (departure == null) {
            throw new TrainException("Scheduled departure time not found on booking; cannot compute cancellation charges");
        }
        Duration until = Duration.between(clock.instant(), departure.toInstant());
        String jClass = booking.getJClass() == null ? "" : booking.getJClass().toUpperCase(Locale.ROOT);
        boolean tatkal = TATKAL_QUOTA.equalsIgnoreCase(booking.getJQuota());
        String cur = booking.getTotalAmountCurrency();
        BigDecimal ticketFare = booking.getTicketFare() == null ? BigDecimal.ZERO : booking.getTicketFare();
        BigDecimal perPassenger = ticketFare.divide(BigDecimal.valueOf(passengerList.size()), 2, RoundingMode.HALF_UP);

        List<Map<String, Object>> passengerCharges = new ArrayList<>();
        BigDecimal totalCharge = BigDecimal.ZERO;
        BigDecimal totalRefund = BigDecimal.ZERO;
        BigDecimal totalFare = BigDecimal.ZERO;
        for (int i = 0; i < psgnToken.length(); i++) {
            if (psgnToken.charAt(i) != 'Y') {
                continue;
            }
            JsonNode p = i < passengerList.size() ? passengerList.get(i) : null;
            String status = firstNonBlank(text(p, "currentStatus"), text(p, "bookingStatus"), "CNF").toUpperCase(Locale.ROOT);
            PassengerCharge c = CancellationCharges.forPassenger(jClass, tatkal, status.startsWith("W"), perPassenger, until);
            Map<String, Object> pc = new LinkedHashMap<>();
            pc.put("position", i + 1);
            pc.put("name", passengerName(p));
            pc.put("status", status);
            pc.put("fare", amt(c.fare(), cur));
            pc.put("cancellationCharge", amt(c.cancellationCharge(), cur));
            pc.put("refundAmount", amt(c.refundAmount(), cur));
            passengerCharges.add(pc);
            totalCharge = totalCharge.add(c.cancellationCharge());
            totalRefund = totalRefund.add(c.refundAmount());
            totalFare = totalFare.add(c.fare());
        }
        if (passengerCharges.isEmpty()) {
            throw new TrainException("psgnToken does not select any passengers");
        }
        totalCharge = money(totalCharge);
        totalRefund = money(totalRefund);
        totalFare = money(totalFare);
        BigDecimal nonRefundable = money(nz(booking.getIrctcServiceCharge()));

        List<Map<String, Object>> priceBreakdown = new ArrayList<>();
        priceBreakdown.add(priceItem(LABEL_TICKET_FARE, amt(totalFare, cur), true));
        priceBreakdown.add(priceItem(LABEL_CANCELLATION_CHARGE, amt(totalCharge, cur), false));
        priceBreakdown.add(priceItem(LABEL_CONVENIENCE_FEE, amt(nonRefundable, cur), false));
        priceBreakdown.add(priceItem(LABEL_ESTIMATED_REFUND, amt(totalRefund, cur), true));

        Map<String, Object> breakdown = new LinkedHashMap<>();
        for (String f : List.of("fare", "baseFare", "totalFare", "tatkalFare", "superfastCharge", "fuelAmount",
                "reservationCharge", "cateringCharge", "otherCharge", "totalConcession", "serviceTax",
                "wpServiceCharge", "wpServiceTax", "travelInsuranceCharge", "travelInsuranceServiceTax")) {
            breakdown.put(f, amt(num(br, f), cur));
        }
        if (num(br, "totalFare").signum() == 0) {
            breakdown.put("totalFare", amt(totalFare, cur));
        }
        breakdown.put("agentServiceCharge", amt(nz(booking.getAgentServiceCharge()), cur));
        breakdown.put("paymentFee", amt(nz(booking.getPaymentFee()), cur));
        breakdown.put("paymentFeeGst", amt(nz(booking.getPaymentFeeGst()), cur));
        breakdown.put("paidAmount", amt(nz(booking.getPaidAmount()), cur));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("mode", "irctc");
        data.put("bookingId", booking.getId());
        data.put("clientTransactionId", booking.getClientTxnId());
        data.put("pnr", booking.getPnr());
        data.put("psgnToken", psgnToken);
        data.put("hoursUntilDeparture", BigDecimal.valueOf(until.toMinutes()).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        data.put("jClass", jClass);
        data.put("isTatkal", tatkal);
        data.put("passengerCharges", passengerCharges);
        data.put("chargesPercent", CancellationCharges.chargesPercent(totalCharge, totalFare));
        data.put("irctcCancellationCharge", amt(totalCharge, cur));
        data.put("irctcRefundAmount", amt(totalRefund, cur));
        data.put("nonRefundableCharges", amt(nonRefundable, cur));
        data.put("refundableAmount", amt(totalRefund, cur));
        data.put("cancellationPriceBreakdown", priceBreakdown);
        data.put("breakdown", breakdown);
        return data;
    }

    private Map<String, Object> estimate(CancellationChargesRequest r) {
        if (r.totalFare() == null) {
            throw new TrainException("Provide either { bookingId, psgnToken } for a live booking, or { totalFare, "
                    + "journeyDate, departureTime, jClass } for a pre-booking estimate");
        }
        String cur = r.totalFare().code();
        ZonedDateTime departure = null;
        if (r.journeyDate() != null && r.journeyDate().length() == 8 && r.departureTime() != null
                && r.jClass() != null && !r.jClass().isBlank()) {
            try {
                departure = departure(LocalDate.parse(r.journeyDate(), DateTimeFormatter.BASIC_ISO_DATE), r.departureTime());
            } catch (DateTimeParseException e) {
                departure = null;
            }
        }
        if (departure == null) {
            throw new TrainException("journeyDate (yyyyMMdd), departureTime (H:mm) and jClass are required for an estimate");
        }
        BigDecimal totalFare = money(Money.valueOf(r.totalFare()).max(BigDecimal.ZERO));
        Duration until = Duration.between(clock.instant(), departure.toInstant());
        boolean tatkal = TATKAL_QUOTA.equalsIgnoreCase(r.jQuota());
        PassengerCharge c = CancellationCharges.forWholeFare(r.jClass(), tatkal, totalFare, until);
        BigDecimal convenience = money(nz(Money.valueOf(r.wpServiceCharge())).add(nz(Money.valueOf(r.wpServiceTax()))));
        BigDecimal agent = money(nz(Money.valueOf(r.agentServiceCharge())));
        BigDecimal pg = money(nz(Money.valueOf(r.paymentFee())).add(nz(Money.valueOf(r.paymentFeeGst()))));
        BigDecimal nonRefundable = CancellationCharges.nonRefundable(Money.valueOf(r.wpServiceCharge()), Money.valueOf(r.wpServiceTax()),
                Money.valueOf(r.agentServiceCharge()), Money.valueOf(r.paymentFee()), Money.valueOf(r.paymentFeeGst()));
        BigDecimal refundable = CancellationCharges.estimatedRefund(Money.valueOf(r.paidAmount()), totalFare, nonRefundable, c.cancellationCharge());

        List<Map<String, Object>> priceBreakdown = new ArrayList<>();
        priceBreakdown.add(priceItem(LABEL_TICKET_FARE, amt(totalFare, cur), true));
        priceBreakdown.add(priceItem(LABEL_CANCELLATION_CHARGE, amt(c.cancellationCharge(), cur), false));
        priceBreakdown.add(priceItem(LABEL_CONVENIENCE_FEE, amt(convenience, cur), false));
        if (agent.signum() > 0) {
            priceBreakdown.add(priceItem(LABEL_AGENT_CHARGE, amt(agent, cur), false));
        }
        if (pg.signum() > 0) {
            priceBreakdown.add(priceItem(LABEL_PG_CHARGES, amt(pg, cur), false));
        }
        priceBreakdown.add(priceItem(LABEL_ESTIMATED_REFUND, amt(refundable, cur), true));

        Map<String, Object> breakdown = new LinkedHashMap<>();
        breakdown.put("fare", amt(nz(Money.valueOf(r.fare())), cur));
        breakdown.put("baseFare", amt(nz(Money.valueOf(r.baseFare())), cur));
        breakdown.put("totalFare", amt(totalFare, cur));
        breakdown.put("tatkalFare", amt(nz(Money.valueOf(r.tatkalFare())), cur));
        breakdown.put("superfastCharge", amt(nz(Money.valueOf(r.superfastCharge())), cur));
        breakdown.put("fuelAmount", amt(nz(Money.valueOf(r.fuelAmount())), cur));
        breakdown.put("reservationCharge", amt(nz(Money.valueOf(r.reservationCharge())), cur));
        breakdown.put("cateringCharge", amt(nz(Money.valueOf(r.cateringCharge())), cur));
        breakdown.put("otherCharge", amt(nz(Money.valueOf(r.otherCharge())), cur));
        breakdown.put("totalConcession", amt(nz(Money.valueOf(r.totalConcession())), cur));
        breakdown.put("serviceTax", amt(nz(Money.valueOf(r.serviceTax())), cur));
        breakdown.put("wpServiceCharge", amt(nz(Money.valueOf(r.wpServiceCharge())), cur));
        breakdown.put("wpServiceTax", amt(nz(Money.valueOf(r.wpServiceTax())), cur));
        breakdown.put("travelInsuranceCharge", amt(nz(Money.valueOf(r.travelInsuranceCharge())), cur));
        breakdown.put("travelInsuranceServiceTax", amt(nz(Money.valueOf(r.travelInsuranceServiceTax())), cur));
        breakdown.put("agentServiceCharge", amt(nz(Money.valueOf(r.agentServiceCharge())), cur));
        breakdown.put("paymentFee", amt(nz(Money.valueOf(r.paymentFee())), cur));
        breakdown.put("paymentFeeGst", amt(nz(Money.valueOf(r.paymentFeeGst())), cur));
        breakdown.put("paidAmount", amt(nz(Money.valueOf(r.paidAmount())), cur));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("mode", "estimate");
        data.put("chargesPercent", CancellationCharges.chargesPercent(c.cancellationCharge(), totalFare));
        data.put("irctcCancellationCharge", amt(c.cancellationCharge(), cur));
        data.put("nonRefundableCharges", amt(nonRefundable, cur));
        data.put("refundableAmount", amt(refundable, cur));
        data.put("cancellationPriceBreakdown", priceBreakdown);
        data.put("breakdown", breakdown);
        return data;
    }

    /** Scheduled departure in IST, or null when the date or time is missing or unparsable. */
    static ZonedDateTime departure(LocalDate journeyDate, String departureTime) {
        if (journeyDate == null || departureTime == null || departureTime.isBlank()) {
            return null;
        }
        try {
            LocalTime time = LocalTime.parse(departureTime.trim(), DateTimeFormatter.ofPattern("H:mm", Locale.ROOT));
            return ZonedDateTime.of(journeyDate, time, IST);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static Object passengerName(JsonNode p) {
        if (p == null) {
            return null;
        }
        JsonNode name = p.get("name");
        if (name != null && name.isArray()) {
            return name.isEmpty() ? null : name.get(0).asText(null);
        }
        return name != null && !name.isNull() ? name.asText(null) : null;
    }

    /** An amount for the response, as {@code {code, value}} in {@code currency} (the deployment's when null). */
    private static Money amt(BigDecimal value, String currency) {
        return Amounts.of(value, currency);
    }

    private static Map<String, Object> priceItem(String label, Money price, boolean refundable) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("label", label);
        m.put("price", price);
        m.put("refundable", refundable);
        return m;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
