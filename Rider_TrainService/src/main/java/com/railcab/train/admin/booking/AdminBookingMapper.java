package com.railcab.train.admin.booking;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.common.money.Money;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.dto.FareBreakdown;
import com.railcab.train.admin.booking.dto.PassengerItem;
import com.railcab.train.admin.booking.dto.PriceBreakdownItem;
import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.refund.RefundEligibility;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Maps {@link TrainBooking} rows to the admin DTOs and CSV rows (port of Aditya's AdminTrainBookingMapper). */
@Component
public class AdminBookingMapper {

    private final ObjectMapper objectMapper;

    /** @param objectMapper used to read the stored JSON columns */
    public AdminBookingMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Charges derived from the booking columns and the stored IRCTC booking response. */
    private record Charges(BigDecimal ticketFare, BigDecimal convenienceFee, BigDecimal catering, BigDecimal insurance,
                           BigDecimal agentCharge, BigDecimal gatewayCharges, BigDecimal netPayable) {
    }

    /**
     * @param irctcStatus the stored IRCTC status
     * @return the display status: Confirmed, Cancelled, Failed or Pending
     */
    public String mapBookingStatus(String irctcStatus) {
        String s = irctcStatus != null ? irctcStatus.toUpperCase(Locale.ROOT) : "";
        if (AdminBookingConstants.CONFIRMED_STATUSES.contains(s)) {
            return AdminBookingConstants.LABEL_CONFIRMED;
        }
        if (AdminBookingConstants.CANCELLED_STATUSES.contains(s)) {
            return AdminBookingConstants.LABEL_CANCELLED;
        }
        if (AdminBookingConstants.FAILED_STATUSES.contains(s)) {
            return AdminBookingConstants.LABEL_FAILED;
        }
        return AdminBookingConstants.LABEL_PENDING;
    }

    /**
     * @param localStatus the stored local payment status
     * @return the display status: Paid, Failed, Refunded or Pending
     */
    public String mapPaymentStatus(String localStatus) {
        String s = localStatus != null ? localStatus.toLowerCase(Locale.ROOT) : "";
        return switch (s) {
            case "paid" -> "Paid";
            case "failed" -> "Failed";
            case "refunded" -> "Refunded";
            default -> "Pending";
        };
    }

    /**
     * Maps one booking for the list and detail screens.
     *
     * @param b    the booking
     * @param user the owner as known to the user directory, or null
     * @return the DTO
     */
    public TrainBookingItem toItem(TrainBooking b, UserSummary user) {
        String bookingStatus = mapBookingStatus(b.getIrctcBookingStatus());
        String paymentStatus = mapPaymentStatus(b.getLocalPaymentStatus());
        String rawPnr = b.getPnr();
        String passengerStatusFallback = AdminBookingConstants.LABEL_CONFIRMED.equals(bookingStatus) ? "CNF" : "WL";
        JsonNode response = parseJson(b.getBookingResponse());
        Charges c = charges(b, response);

        String cur = b.getTotalAmountCurrency();
        FareBreakdown fare = new FareBreakdown(amount(c.ticketFare(), cur), amount(c.convenienceFee(), cur),
                amount(nz(b.getTotalAmount()), cur), amount(nz(b.getPaymentFee()), cur), amount(nz(b.getPaymentFeeGst()), cur),
                nz(b.getPaymentFeePct()), amount(nz(b.getPlatformCommission()), cur), amount(nz(b.getPlatformGst()), cur));

        List<PriceBreakdownItem> priceBreakdown = new ArrayList<>();
        priceBreakdown.add(new PriceBreakdownItem("Ticket Fare", amount(c.ticketFare(), cur), null));
        if (c.catering().signum() > 0) {
            priceBreakdown.add(new PriceBreakdownItem("Catering Charge", amount(c.catering(), cur), true));
        }
        if (c.insurance().signum() > 0) {
            priceBreakdown.add(new PriceBreakdownItem("Travel Insurance Premium (Incl. of GST)", amount(c.insurance(), cur), null));
        }
        priceBreakdown.add(new PriceBreakdownItem("IRCTC Convenience Fee (Incl. of GST)", amount(c.convenienceFee(), cur), null));
        priceBreakdown.add(new PriceBreakdownItem("Agent Service Charge", amount(c.agentCharge(), cur), null));
        priceBreakdown.add(new PriceBreakdownItem("Payment Gateway Charges (Incl. of GST)", amount(c.gatewayCharges(), cur), null));
        priceBreakdown.add(new PriceBreakdownItem("Net Payable Amount", amount(c.netPayable(), cur), null));

        String userName = user != null && user.name() != null ? user.name() : "";
        String userPhone = user != null && user.phone() != null ? user.phone() : orEmpty(b.getContactMobile());
        BigDecimal refundedAmount = b.getRefundedAmount();

        return new TrainBookingItem(String.valueOf(b.getId()), rawPnr != null ? rawPnr : "—", userName, userPhone,
                orEmpty(b.getUserId()), orEmpty(b.getTrainNo()), orEmpty(b.getTrainName()),
                b.getJourneyDate() != null ? b.getJourneyDate().toString() : "",
                orEmpty(b.getFromStn()), orEmpty(b.getFromStn()), orEmpty(b.getToStn()), orEmpty(b.getToStn()),
                orEmpty(b.getJClass()), parsePassengers(b.getPassengers(), passengerStatusFallback), amount(c.netPayable(), cur), fare,
                priceBreakdown, paymentStatus, "", firstNonBlank(b.getRazorpayPaymentId(), b.getTransactionId()),
                orEmpty(b.getRazorpayOrderId()), orEmpty(b.getRazorpayPaymentId()), orEmpty(b.getRazorpayRefundId()),
                RefundEligibility.unticketedRefundable(b), refundedAmount != null
                        ? Amounts.of(refundedAmount, b.getRefundedAmountCurrency())
                        : Amounts.of(b.getRefundAmount(), b.getRefundAmountCurrency()),
                b.getRefundedAt() != null ? b.getRefundedAt().toString() : null, b.getReconciliationNotes(), bookingStatus,
                b.getCreatedAt() != null ? b.getCreatedAt().toString() : "", orEmpty(b.getIrctcUserLogin()),
                orEmpty(b.getReservationId()), orEmpty(b.getBoardingPoint()), 0, orEmpty(b.getJQuota()),
                RefundEligibility.refundStatus(b), Amounts.of(refundedAmount, b.getRefundedAmountCurrency()),
                b.getRefundFlaggedAt() != null ? b.getRefundFlaggedAt().toString() : null);
    }

    /**
     * Builds one CSV row in the order of {@link AdminBookingConstants#EXPORT_HEADERS}. Only scalar
     * columns are exported: no raw JSON column and no passenger identity data.
     *
     * @param b    the booking
     * @param user the owner as known to the user directory, or null
     * @return the cells
     */
    public List<Object> toExportRow(TrainBooking b, UserSummary user) {
        JsonNode response = parseJson(b.getBookingResponse());
        Charges c = charges(b, response);
        String userName = user != null && user.name() != null ? user.name() : "";
        String userPhone = user != null && user.phone() != null ? user.phone() : orEmpty(b.getContactMobile());
        int passengerCount = parsePassengers(b.getPassengers(), "WL").size();

        List<Object> row = new ArrayList<>(AdminBookingConstants.EXPORT_HEADERS.size());
        row.add(b.getId());
        row.add(orEmpty(b.getPnr()));
        row.add(userName);
        row.add(userPhone);
        row.add(orEmpty(b.getTrainNo()));
        row.add(orEmpty(b.getTrainName()));
        row.add(b.getJourneyDate() != null ? b.getJourneyDate().toString() : "");
        row.add(orEmpty(b.getFromStn()));
        row.add(orEmpty(b.getToStn()));
        row.add(orEmpty(b.getJClass()));
        row.add(orEmpty(b.getJQuota()));
        row.add(passengerCount);
        row.add(money(c.ticketFare()));
        row.add(money(c.catering()));
        row.add(money(c.insurance()));
        row.add(money(c.convenienceFee()));
        row.add(money(c.agentCharge()));
        row.add(money(c.gatewayCharges()));
        row.add(nz(b.getPaymentFeePct()));
        row.add(money(c.netPayable()));
        row.add(money(nz(b.getTotalAmount())));
        row.add(mapPaymentStatus(b.getLocalPaymentStatus()));
        row.add(mapBookingStatus(b.getIrctcBookingStatus()));
        row.add(b.getCreatedAt() != null ? b.getCreatedAt().toString() : "");
        row.add(orEmpty(b.getIrctcUserLogin()));
        return row;
    }

    private Charges charges(TrainBooking b, JsonNode response) {
        BigDecimal responseFare = decimal(response.path("totalFare"));
        BigDecimal ticketFare = responseFare != null ? responseFare : nz(b.getTicketFare());
        BigDecimal wpSum = nz(decimal(response.path("wpServiceCharge"))).add(nz(decimal(response.path("wpServiceTax"))));
        BigDecimal convenience = wpSum.signum() != 0 ? wpSum : nz(b.getIrctcServiceCharge());
        BigDecimal catering = nz(decimal(response.path("cateringCharge")));
        BigDecimal insurance = nz(decimal(response.path("travelInsuranceCharge")))
                .add(nz(decimal(response.path("travelInsuranceServiceTax"))));
        BigDecimal agent = b.getAgentServiceCharge() != null ? b.getAgentServiceCharge() : nz(b.getPlatformCommission());
        BigDecimal gateway = nz(b.getPaymentFee()).add(nz(b.getPaymentFeeGst()));
        BigDecimal paid = nz(b.getPaidAmount());
        BigDecimal fallback = nz(b.getTotalAmount()).add(nz(b.getPlatformCommission())).add(nz(b.getPlatformGst()));
        return new Charges(ticketFare, convenience, catering, insurance, agent, gateway,
                paid.signum() != 0 ? paid : fallback);
    }

    private List<PassengerItem> parsePassengers(String raw, String statusFallback) {
        JsonNode array = parseJson(raw);
        List<PassengerItem> passengers = new ArrayList<>();
        if (!array.isArray()) {
            return passengers;
        }
        for (JsonNode p : array) {
            String seat = p.hasNonNull("seatNo") ? p.path("seatNo").asText() : null;
            String status = p.hasNonNull("bookingStatus") ? p.path("bookingStatus").asText()
                    : p.hasNonNull("currentStatus") ? p.path("currentStatus").asText() : statusFallback;
            passengers.add(new PassengerItem(p.path("passengerName").asText(""), p.path("passengerAge").asInt(0),
                    p.hasNonNull("passengerGender") ? p.path("passengerGender").asText() : "M",
                    p.path("passengerBerthChoice").asText(""), seat, status, p.path("passengerCardType").asText(""),
                    p.path("passengerCardNumber").asText("")));
        }
        return passengers;
    }

    /**
     * Same as {@link #parsePassengers} but with the identity number blanked, for screens that list many
     * bookings and must not spread ID numbers (dashboard recent activity).
     *
     * @param raw the stored passengers JSON
     * @param fallbackStatus status shown when a passenger has none
     * @return passengers without ID numbers
     */
    public List<PassengerItem> passengersWithoutIdNumbers(String raw, String fallbackStatus) {
        return parsePassengers(raw, fallbackStatus).stream()
                .map(p -> new PassengerItem(p.name(), p.age(), p.gender(), p.berth(), p.seat(), p.status(), p.idType(), ""))
                .toList();
    }

    private JsonNode parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return NullNode.getInstance();
        }
        try {
            return objectMapper.readTree(raw);
        } catch (JsonProcessingException e) {
            return NullNode.getInstance();
        }
    }

    /** @return the numeric value of a JSON node, or null when absent or not a number */
    private static BigDecimal decimal(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        try {
            return new BigDecimal(node.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** A charge as the API returns it: rounded, in the booking's currency. */
    private static Money amount(BigDecimal value, String currency) {
        return Amounts.of(money(value), currency);
    }

    private static BigDecimal money(BigDecimal value) {
        return nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String orEmpty(String s) {
        return s != null ? s : "";
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : orEmpty(b);
    }
}
