package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.railcab.train.cancellation.CancellationJson.arrayOrSingleton;
import static com.railcab.train.cancellation.CancellationJson.firstOrObject;
import static com.railcab.train.cancellation.CancellationJson.plain;

/**
 * Shapes IRCTC enquiry responses (Vikalp trains, TDR details, refund details) into the payloads the
 * mobile apps already consume. Field names are those of the original Aditya API. IRCTC values are
 * converted to plain Java values so the payload does not depend on the web layer's JSON library.
 */
final class CancellationResponseMapper {

    private static final List<String> RUNNING_DAYS = List.of("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun");
    private static final List<String> TDR_BOOKING_FIELDS = List.of("trainNumber", "trainName", "journeyClass",
            "journeyQuota", "bookedQuota", "fromStn", "destStn", "boardingStn", "reservationUpTo", "journeyDate",
            "boardingDate", "destArrvDate", "departureTime", "arrivalTime", "bookingDate", "reservationStatus",
            "trainChartStatus", "ticketType", "transactionStatusEtTkt", "vikalpStatus", "cancellationStatus",
            "totalFare", "wpServiceCharge", "wpServiceTax", "serviceChargeTotal", "cateringCharge", "distance",
            "noOfBkdPsgn", "noOfCanPsgn", "insuranceOpted", "transactionId", "reservationId", "tktBookedFrom");

    private CancellationResponseMapper() {
    }

    /** Vikalp alternate-train list. */
    static Map<String, Object> vikalpTrains(Long bookingId, String clientTxnId, String reservationId, JsonNode resp) {
        List<Map<String, Object>> trains = new ArrayList<>();
        for (JsonNode t : CancellationJson.arrayOrSingleton(resp.get("trainBtwnStnsList"))) {
            Map<String, Object> item = new LinkedHashMap<>();
            for (String f : List.of("trainNumber", "trainName", "fromStnCode", "toStnCode", "arrivalTime",
                    "departureTime", "departureDate", "distance", "duration")) {
                item.put(f, plain(t.get(f)));
            }
            item.put("avlClasses", orEmptyList(t.get("avlClasses")));
            Map<String, Object> days = new LinkedHashMap<>();
            for (String d : RUNNING_DAYS) {
                days.put(d.toLowerCase(java.util.Locale.ROOT), plain(t.get("running" + d)));
            }
            item.put("runningDays", days);
            item.put("sNo", plain(t.get("sNo")));
            item.put("trainType", orEmptyList(t.get("trainType")));
            trains.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", bookingId);
        data.put("clientTransactionId", clientTxnId);
        data.put("reservationId", reservationId);
        data.put("maxNoOfVikalpTrains", resp.get("maxNoOfVikalpTrains") != null ? plain(resp.get("maxNoOfVikalpTrains")) : 5);
        data.put("quotaList", orEmptyList(resp.get("quotaList")));
        data.put("vikalpInSpecialTrains", resp.get("vikalpInSpecialTrains") != null ? plain(resp.get("vikalpInSpecialTrains")) : Boolean.FALSE);
        data.put("trainList", trains);
        data.put("serverId", plain(resp.get("serverId")));
        data.put("timeStamp", plain(resp.get("timeStamp")));
        return data;
    }

    /** TDR details from IRCTC booking history. */
    static Map<String, Object> tdrDetails(Long bookingId, String clientTxnId, String reservationId, String irctcUserLogin,
                                           JsonNode resp) {
        JsonNode entry = firstOrObject(resp.get("bookingResponseList"));
        JsonNode resv = firstOrObject(entry.get("resvDetails"));
        JsonNode reasons = resp.get("tdrReasonList");
        boolean eligible = reasons != null && reasons.isArray() && !reasons.isEmpty();

        Map<String, Object> booking = new LinkedHashMap<>();
        booking.put("pnr", plain(entry.get("pnrNumber")));
        for (String f : TDR_BOOKING_FIELDS) {
            booking.put(f, plain(entry.get(f)));
        }
        booking.put("eligibleForCancel", resp.get("eligibleForCancel") != null ? plain(resp.get("eligibleForCancel")) : "false");
        booking.put("totalCollectible", CancellationJson.amount(entry.get("totalCollectibleAmount")));

        List<Map<String, Object>> passengers = new ArrayList<>();
        for (JsonNode p : arrayOrSingleton(entry.get("psgnDtlList"))) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("serialNumber", plain(p.get("passengerSerialNumber")));
            pm.put("name", plain(p.get("passengerName")));
            pm.put("age", plain(p.get("passengerAge")));
            pm.put("gender", plain(p.get("passengerGender")));
            pm.put("bookingStatus", plain(p.get("bookingStatus")));
            pm.put("bookingStatusDetails", plain(p.get("bookingStatusDetails")));
            pm.put("currentStatus", plain(p.get("currentStatus")));
            pm.put("bookingCoach", plain(p.get("bookingCoachId")));
            pm.put("bookingBerth", plain(p.get("bookingBerthNo")));
            pm.put("bookingBerthCode", plain(p.get("bookingBerthCode")));
            pm.put("currentCoach", plain(p.get("currentCoachId")));
            pm.put("currentBerth", plain(p.get("currentBerthNo")));
            pm.put("passengerBerthChoice", plain(p.get("passengerBerthChoice")));
            pm.put("passengerNetFare", CancellationJson.amount(p.get("passengerNetFare")));
            pm.put("amountDeducted", CancellationJson.amount(p.get("psgnAmountDeducted")));
            pm.put("amountRefunded", CancellationJson.amount(p.get("psgnAmountRefunded")));
            passengers.add(pm);
        }

        Map<String, Object> reservation = new LinkedHashMap<>();
        reservation.put("reservationId", plain(resv.get("reservationId")));
        reservation.put("reservationMode", plain(resv.get("reservationMode")));
        reservation.put("reservationStatus", plain(resv.get("reservationStatus")));
        reservation.put("paymentType", plain(resv.get("paymentType")));
        reservation.put("transactionDate", plain(resv.get("transactionDate")));
        reservation.put("totalAmount", CancellationJson.amount(resv.get("totalAmntRes")));
        reservation.put("mobileNumber", plain(resv.get("mobileNumber")));
        reservation.put("noOfTicket", plain(resv.get("noOfTicket")));
        reservation.put("refundStatus", plain(resv.get("refundStatusRes")));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", bookingId);
        data.put("clientTransactionId", clientTxnId);
        data.put("irctcTransactionId", reservationId);
        data.put("irctcUserLogin", irctcUserLogin);
        data.put("booking", booking);
        data.put("passengers", passengers);
        data.put("reservationDetails", reservation);
        data.put("tdrReasonList", orEmptyList(reasons));
        data.put("tdrEligible", eligible);
        data.put("irctcRaw", plain(resp));
        return data;
    }

    /** Refund details of one cancellation. */
    static Map<String, Object> refundDetails(Long bookingId, String clientTxnId, String reservationId, String agentCanId,
                                              String cancelledAt, JsonNode resp) {
        JsonNode raw = resp.get("canList") != null && !resp.get("canList").isNull()
                ? resp.get("canList") : resp.get("cancellationDetailList");
        List<Map<String, Object>> cancellations = new ArrayList<>();
        for (JsonNode c : arrayOrSingleton(raw)) {
            Map<String, Object> cm = new LinkedHashMap<>();
            cm.put("pnr", plain(c.get("pnrNo")));
            cm.put("passengerName", plain(c.get("name")));
            cm.put("amountCollected", CancellationJson.amount(c.get("amountCollected")));
            cm.put("cashDeducted", CancellationJson.amount(c.get("cashDeducted")));
            cm.put("refundAmount", CancellationJson.amount(c.get("refundAmount")));
            cm.put("currentStatus", plain(c.get("currentStatus")));
            cm.put("cancelledDate", plain(c.get("cancelledDate")));
            cm.put("cancellationId", plain(c.get("cancellationId")));
            cancellations.add(cm);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookingId", bookingId);
        data.put("clientTransactionId", clientTxnId);
        data.put("reservationId", reservationId);
        data.put("agentCanId", agentCanId);
        data.put("cancelledAt", cancelledAt);
        data.put("totalRefundAmount", CancellationJson.amount(resp.get("totalAmount")));
        data.put("cancellations", cancellations);
        data.put("irctcRaw", plain(resp));
        return data;
    }

    private static Object orEmptyList(JsonNode node) {
        Object v = plain(node);
        return v == null ? List.of() : v;
    }
}
