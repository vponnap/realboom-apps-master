package com.railcab.train.ticket;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

/**
 * The normalised ticket used to render the Electronic Reservation Slip (ERS): the booking row merged
 * with IRCTC's stored booking response. Display strings, not typed values; escaping happens when the
 * HTML is generated.
 *
 * @param pnr                PNR
 * @param reservationId      IRCTC transaction / reservation id
 * @param trainNo            train number
 * @param trainName          train name
 * @param journeyDate        journey date, yyyyMMdd or IRCTC format
 * @param bookingDate        booking time text
 * @param displayJourneyDate journey date, yyyy-MM-dd
 * @param displayArrivalDate arrival date, yyyy-MM-dd
 * @param boardingPointDate  boarding date, yyyy-MM-dd
 * @param fromStn            from station code
 * @param fromStnName        from station name
 * @param destStn            destination station code
 * @param destStnName        destination station name
 * @param travelClass        class code
 * @param quota              quota code
 * @param cancelledCount     passengers cancelled
 * @param totalPassengers    passengers on the ticket
 * @param fareDetails        fare breakdown
 * @param departureTime      departure time
 * @param arrivalTime        arrival time
 * @param distance           distance in km
 * @param timeTableFlag      1 when the timetable is not final
 * @param informationMessage IRCTC information messages
 * @param boardingPoint      boarding station code
 * @param boardingPointName  boarding station name
 * @param boardingTime       boarding time
 * @param passengerList      IRCTC passenger objects
 * @param status             SUCCESS, PENDING, FAILED, CANCELLED or PARTIALLY_CANCELLED
 * @param raw                IRCTC's stored booking response
 */
public record TicketData(
        String pnr,
        String reservationId,
        String trainNo,
        String trainName,
        String journeyDate,
        String bookingDate,
        String displayJourneyDate,
        String displayArrivalDate,
        String boardingPointDate,
        String fromStn,
        String fromStnName,
        String destStn,
        String destStnName,
        String travelClass,
        String quota,
        int cancelledCount,
        int totalPassengers,
        FareDetails fareDetails,
        String departureTime,
        String arrivalTime,
        String distance,
        int timeTableFlag,
        List<String> informationMessage,
        String boardingPoint,
        String boardingPointName,
        String boardingTime,
        List<JsonNode> passengerList,
        String status,
        JsonNode raw) {

    /**
     * Fare breakdown as two-decimal strings.
     *
     * @param ticketFare         ticket fare
     * @param convenienceFee     IRCTC convenience fee
     * @param grandTotal         IRCTC grand total
     * @param insurance          travel insurance
     * @param catering           catering
     * @param pgCharges          payment gateway charges incl. GST
     * @param agentServiceCharge agent service charge
     * @param paidAmount         amount paid by the customer
     */
    public record FareDetails(
            String ticketFare,
            String convenienceFee,
            String grandTotal,
            String insurance,
            String catering,
            String pgCharges,
            String agentServiceCharge,
            String paidAmount) {
    }
}
