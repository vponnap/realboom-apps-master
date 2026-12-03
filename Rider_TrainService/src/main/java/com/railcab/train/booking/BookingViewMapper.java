package com.railcab.train.booking;

import com.railcab.train.common.money.Amounts;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.station.StationDirectory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the list-item and detail views of a booking. Field names (snake_case plus a few camelCase
 * computed fields) are the ones the Aditya apps already read. Internal fields such as the callback
 * nonce are never exposed. Cab-linking fields are returned empty: cab bookings belong to another
 * service.
 */
@Component
public class BookingViewMapper {

    private final BookingJson json;
    private final StationDirectory stations;

    /**
     * @param json     JSON helper
     * @param stations station code to name directory
     */
    public BookingViewMapper(BookingJson json, StationDirectory stations) {
        this.json = json;
        this.stations = stations;
    }

    /**
     * @param b        a booking
     * @param codeMap  station code to name
     * @return the list item
     */
    public Map<String, Object> listItem(TrainBooking b, Map<String, String> codeMap) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("client_txn_id", b.getClientTxnId());
        m.put("train_no", b.getTrainNo());
        m.put("train_name", b.getTrainName());
        String journeyDate = formatYyyyMmDd(b.getJourneyDate());
        m.put("journey_date", journeyDate);
        m.put("from_stn", b.getFromStn());
        m.put("to_stn", b.getToStn());
        m.put("j_class", b.getJClass());
        m.put("j_quota", b.getJQuota());
        m.put("boarding_point", b.getBoardingPoint());
        m.put("pnr", b.getPnr());
        m.put("irctc_booking_status", b.getIrctcBookingStatus());
        m.put("local_payment_status", b.getLocalPaymentStatus());
        m.put("total_amount", Amounts.of(b.getTotalAmount(), b.getTotalAmountCurrency()));
        m.put("ticket_fare", Amounts.of(b.getTicketFare(), b.getTicketFareCurrency()));
        m.put("irctc_service_charge", Amounts.of(b.getIrctcServiceCharge(), b.getIrctcServiceChargeCurrency()));
        m.put("payment_fee", Amounts.of(b.getPaymentFee(), b.getPaymentFeeCurrency()));
        m.put("payment_fee_gst", Amounts.of(b.getPaymentFeeGst(), b.getPaymentFeeGstCurrency()));
        m.put("payment_fee_pct", b.getPaymentFeePct());
        m.put("paid_amount", Amounts.of(b.getPaidAmount(), b.getPaidAmountCurrency()));
        m.put("passengers", json.toPlain(normalizedPassengers(b)));
        m.put("booking_response", json.toPlain(json.parseOrNull(b.getBookingResponse())));
        m.put("created_at", b.getCreatedAt());
        m.put("updated_at", b.getUpdatedAt());
        m.put("fromStationName", codeMap.getOrDefault(b.getFromStn(), b.getFromStn()));
        m.put("toStationName", codeMap.getOrDefault(b.getToStn(), b.getToStn()));
        m.put("boardingPointName", b.getBoardingPoint() != null ? codeMap.getOrDefault(b.getBoardingPoint(), b.getBoardingPoint()) : null);
        addComputedTrainTimeFields(m, journeyDate, b.getBookingResponse());
        addEmptyCabFields(m);
        return m;
    }

    /**
     * @param b a booking
     * @return the detail view
     */
    public Map<String, Object> detail(TrainBooking b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", b.getId());
        m.put("user_id", b.getUserId());
        m.put("irctc_user_login", b.getIrctcUserLogin());
        m.put("client_txn_id", b.getClientTxnId());
        m.put("train_no", b.getTrainNo());
        m.put("train_name", b.getTrainName());
        m.put("from_stn", b.getFromStn());
        m.put("to_stn", b.getToStn());
        m.put("boarding_point", b.getBoardingPoint());
        String journeyDate = formatYyyyMmDd(b.getJourneyDate());
        m.put("journey_date", journeyDate);
        m.put("j_class", b.getJClass());
        m.put("j_quota", b.getJQuota());
        m.put("contact_mobile", b.getContactMobile());
        m.put("contact_email", b.getContactEmail());
        m.put("passengers", json.toPlain(json.parseOrNull(b.getPassengers())));
        m.put("infant_list", json.toPlain(json.parseOrNull(b.getInfantList())));
        m.put("avl_response", json.toPlain(json.parseOrNull(b.getAvlResponse())));
        m.put("booking_response", json.toPlain(json.parseOrNull(b.getBookingResponse())));
        m.put("gst_details", json.toPlain(json.parseOrNull(b.getGstDetails())));
        m.put("pnr", b.getPnr());
        m.put("reservation_id", b.getReservationId());
        m.put("irctc_booking_status", b.getIrctcBookingStatus());
        m.put("attempts_count", b.getAttemptsCount());
        m.put("ticket_fare", Amounts.of(b.getTicketFare(), b.getTicketFareCurrency()));
        m.put("catering_charge", Amounts.of(b.getCateringCharge(), b.getCateringChargeCurrency()));
        m.put("irctc_service_charge", Amounts.of(b.getIrctcServiceCharge(), b.getIrctcServiceChargeCurrency()));
        m.put("agent_service_charge", Amounts.of(b.getAgentServiceCharge(), b.getAgentServiceChargeCurrency()));
        m.put("our_service_charge", Amounts.of(b.getOurServiceCharge(), b.getOurServiceChargeCurrency()));
        m.put("platform_commission", Amounts.of(b.getPlatformCommission(), b.getPlatformCommissionCurrency()));
        m.put("platform_commission_pct", b.getPlatformCommissionPct());
        m.put("platform_gst", Amounts.of(b.getPlatformGst(), b.getPlatformGstCurrency()));
        m.put("payment_fee", Amounts.of(b.getPaymentFee(), b.getPaymentFeeCurrency()));
        m.put("payment_fee_pct", b.getPaymentFeePct());
        m.put("payment_fee_gst", Amounts.of(b.getPaymentFeeGst(), b.getPaymentFeeGstCurrency()));
        m.put("total_amount", Amounts.of(b.getTotalAmount(), b.getTotalAmountCurrency()));
        m.put("paid_amount", Amounts.of(b.getPaidAmount(), b.getPaidAmountCurrency()));
        m.put("local_payment_status", b.getLocalPaymentStatus());
        m.put("razorpay_order_id", b.getRazorpayOrderId());
        m.put("razorpay_payment_id", b.getRazorpayPaymentId());
        m.put("razorpay_refund_id", b.getRazorpayRefundId());
        m.put("transaction_id", b.getTransactionId());
        m.put("refund_amount", Amounts.of(b.getRefundAmount(), b.getRefundAmountCurrency()));
        m.put("refunded_at", b.getRefundedAt());
        m.put("refund_status", b.getRefundStatus());
        m.put("refunded_amount", Amounts.of(b.getRefundedAmount(), b.getRefundedAmountCurrency()));
        m.put("reconciliation_status", b.getReconciliationStatus());
        m.put("reconciliation_notes", b.getReconciliationNotes());
        m.put("last_reconciliation_at", b.getLastReconciliationAt());
        m.put("next_reconciliation_at", b.getNextReconciliationAt());
        m.put("created_at", b.getCreatedAt());
        m.put("updated_at", b.getUpdatedAt());
        // Passengers merged with their live status from the booking response, as the list view does.
        m.put("passengers_with_status", json.toPlain(normalizedPassengers(b)));
        addComputedTrainTimeFields(m, journeyDate, b.getBookingResponse());
        addEmptyCabFields(m);
        m.put("irctc_live_details", null);
        return m;
    }

    /**
     * @return the station code to name map used by list items
     */
    public Map<String, String> stationNames() {
        return stations.codeToNameMap();
    }

    private static void addEmptyCabFields(Map<String, Object> m) {
        Map<String, Object> types = new LinkedHashMap<>();
        types.put("home_to_station", false);
        types.put("station_to_home", false);
        m.put("has_linked_cab", false);
        m.put("linked_cab_booking", null);
        m.put("linked_cab_bookings", List.of());
        m.put("cab_journey_types_booked", types);
    }

    private ArrayNode normalizedPassengers(TrainBooking b) {
        JsonNode stored = json.parseOrNull(b.getPassengers());
        JsonNode br = json.parseOrEmptyObject(b.getBookingResponse());
        JsonNode brPassengers = br.has("psgnDtlList") ? br.get("psgnDtlList") : br.has("passengerList") ? br.get("passengerList") : null;
        ArrayNode result = json.mapper().createArrayNode();
        if (stored != null && stored.isArray()) {
            for (int i = 0; i < stored.size(); i++) {
                JsonNode item = stored.get(i);
                ObjectNode p = item.isObject() ? ((ObjectNode) item).deepCopy() : json.mapper().createObjectNode();
                JsonNode brP = (brPassengers != null && brPassengers.isArray() && i < brPassengers.size()) ? brPassengers.get(i) : null;
                JsonNode status = brP != null ? brP.get("currentStatus") : null;
                if (status != null && !status.isNull()) {
                    p.set("currentStatus", status);
                    p.put("cancelled", "CAN".equals(status.asText()));
                } else {
                    p.putNull("currentStatus");
                    p.put("cancelled", false);
                }
                result.add(p);
            }
        }
        return result;
    }

    private void addComputedTrainTimeFields(Map<String, Object> m, String journeyDate, String bookingResponseRaw) {
        JsonNode br = json.parseOrEmptyObject(bookingResponseRaw);
        String trainDate = toDashedDate(journeyDate);
        String trainTime = textOrNull(br, "departureTime");
        String trainDatetime = (trainDate != null && trainTime != null) ? trainDate + " " + trainTime + ":00" : null;
        String[] dest = parseDestArrival(textOrNull(br, "destArrvDate"));
        m.put("trainDate", trainDate);
        m.put("trainTime", trainTime);
        m.put("trainDatetime", trainDatetime);
        m.put("trainDestDate", dest != null ? dest[0] : null);
        m.put("trainDestTime", dest != null ? dest[1] : null);
        m.put("trainDestDatetime", dest != null ? dest[0] + " " + dest[1] + ":00" : null);
    }

    private static String formatYyyyMmDd(LocalDate date) {
        return date != null ? date.format(DateTimeFormatter.BASIC_ISO_DATE) : null;
    }

    private static String toDashedDate(String yyyymmdd) {
        if (yyyymmdd == null || yyyymmdd.length() != 8) {
            return null;
        }
        return yyyymmdd.substring(0, 4) + "-" + yyyymmdd.substring(4, 6) + "-" + yyyymmdd.substring(6, 8);
    }

    /** Parses IRCTC's {@code dd-MM-yyyy HH:mm:ss.S} into {@code [yyyy-MM-dd, HH:mm]}, or null. */
    static String[] parseDestArrival(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] parts = raw.trim().split(" ");
        if (parts.length < 2) {
            return null;
        }
        String[] dp = parts[0].split("-");
        if (dp.length != 3) {
            return null;
        }
        String time = parts[1].split("\\.")[0];
        if (time.length() >= 5) {
            time = time.substring(0, 5);
        }
        return new String[] {dp[2] + "-" + dp[1] + "-" + dp[0], time};
    }

    private static String textOrNull(JsonNode obj, String field) {
        JsonNode v = obj == null ? null : obj.path(field);
        return (v == null || v.isMissingNode() || v.isNull()) ? null : v.asText();
    }
}
