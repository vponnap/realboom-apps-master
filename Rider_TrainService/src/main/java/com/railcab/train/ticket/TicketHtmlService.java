package com.railcab.train.ticket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the Electronic Reservation Slip (ERS) as XHTML: {@link #normalizeTrainBooking} turns a booking
 * row plus IRCTC's stored booking response into {@link TicketData}, {@link #generateTicketHtml} renders it.
 *
 * <p>Every dynamic value (passenger names, station names, IRCTC text, GST fields, ...) goes through
 * {@link #esc(String)} before it is placed in the markup, so a passenger called {@code <script>} can
 * not inject markup. The page references no remote resource: the QR code is an embedded data URI and
 * the logos of the original template (which were remote images) are replaced by text.
 */
@Service
public class TicketHtmlService {

    private static final Pattern TIME = Pattern.compile("(\\d{2}:\\d{2})");
    private static final Pattern DDMMYYYY = Pattern.compile("(\\d{2})-(\\d{2})-(\\d{4})");
    private static final Pattern IST_SUFFIX = Pattern.compile("(?i)\\s*IST\\s*$");
    private static final Pattern XML_INVALID = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFE\\uFFFF]");

    private final ObjectMapper objectMapper;
    private final TicketQrCodeGenerator qrCodeGenerator;
    private final String agentName;
    private final String supportEmail;
    private final String supportPhone;

    /**
     * Creates the service.
     *
     * @param objectMapper    JSON mapper
     * @param qrCodeGenerator local QR renderer
     * @param agentName       principal agent name printed on the ticket
     * @param supportEmail    customer care e-mail printed on the ticket
     * @param supportPhone    customer care phone printed on the ticket
     */
    public TicketHtmlService(ObjectMapper objectMapper, TicketQrCodeGenerator qrCodeGenerator,
                             @Value("${railcab.train.ticket.agent-name:Aditya RailCab Pvt Ltd.}") String agentName,
                             @Value("${railcab.train.ticket.support-email:support@railcab.in}") String supportEmail,
                             @Value("${railcab.train.ticket.support-phone:1800-RAIL-CAB}") String supportPhone) {
        this.objectMapper = objectMapper;
        this.qrCodeGenerator = qrCodeGenerator;
        this.agentName = agentName;
        this.supportEmail = supportEmail;
        this.supportPhone = supportPhone;
    }

    // ---- booking row -> TicketData ---------------------------------------------------------------

    /**
     * Merges the booking row with IRCTC's stored booking response.
     *
     * @param row the booking
     * @return the normalised ticket
     */
    public TicketData normalizeTrainBooking(TrainBooking row) {
        JsonNode raw = parseJson(row.getBookingResponse());

        List<JsonNode> passengers = new ArrayList<>();
        JsonNode passengersArr = raw.has("psgnDtlList") && raw.get("psgnDtlList").isArray() ? raw.get("psgnDtlList")
                : raw.has("passengerList") && raw.get("passengerList").isArray() ? raw.get("passengerList") : null;
        if (passengersArr != null) {
            passengersArr.forEach(passengers::add);
        }

        String pnr = firstNonEmpty(row.getPnr(), text(raw, "pnrNumber"));
        String reservationId = firstNonEmpty(text(raw, "txnId"), text(raw, "reservationId"), text(raw, "reservationID"),
                row.getReservationId(), row.getTransactionId());

        String trainNo = firstNonEmpty(row.getTrainNo(), text(raw, "trainNumber"), text(raw, "trainNo"));
        String trainName = firstNonEmpty(text(raw, "trainName"), row.getTrainName(), "Train " + trainNo);

        String rowJourneyDate = row.getJourneyDate() != null ? row.getJourneyDate().format(DateTimeFormatter.BASIC_ISO_DATE) : null;
        String journeyDate = firstNonEmpty(rowJourneyDate, text(raw, "journeyDate"));
        String displayJourneyDate = formatDateToYMD(firstNonEmpty(text(raw, "journeyDate"), journeyDate));
        String displayArrivalDate = orDefault(
                formatDateToYMD(firstNonEmpty(text(raw, "destArrvDate"), text(raw, "arrivalDate"))), displayJourneyDate);

        String boardingDateStr = orEmpty(text(raw, "boardingDate"));
        Matcher boardingTimeMatch = TIME.matcher(boardingDateStr);
        String boardingStationTime = boardingTimeMatch.find() ? boardingTimeMatch.group(1) : null;
        String boardingPointDate = orDefault(formatDateToYMD(boardingDateStr), displayJourneyDate);

        String fromStn = firstNonEmpty(row.getFromStn(), text(raw, "fromStn"), text(raw, "boardingStn"));
        String fromStnName = firstNonEmpty(text(raw, "fromStnName"), text(raw, "boardingStnName"), fromStn);
        String destStn = firstNonEmpty(row.getToStn(), text(raw, "destStn"), text(raw, "resvnUptoStn"));
        String destStnName = firstNonEmpty(text(raw, "destStnName"), text(raw, "resvnUptoStnName"), destStn);

        String travelClass = firstNonEmpty(row.getJClass(), text(raw, "class"), text(raw, "journeyClass"), "SL");
        String quota = firstNonEmpty(row.getJQuota(), text(raw, "quota"), text(raw, "journeyQuota"), "GN");

        BigDecimal rawTotalFare = dec(text(raw, "totalFare"));
        BigDecimal ticketFare = rawTotalFare.signum() != 0 ? rawTotalFare : nz(row.getTicketFare());
        BigDecimal convenienceFee = dec(text(raw, "serviceChargeTotal"));
        if (convenienceFee.signum() == 0) {
            convenienceFee = dec(text(raw, "wpServiceCharge")).add(dec(text(raw, "wpServiceTax")));
        }
        if (convenienceFee.signum() == 0) {
            convenienceFee = nz(row.getIrctcServiceCharge());
        }
        BigDecimal grandTotal = dec(text(raw, "totalCollectibleAmount"));
        if (grandTotal.signum() == 0) {
            grandTotal = dec(text(raw, "totalAmount"));
        }
        if (grandTotal.signum() == 0) {
            grandTotal = ticketFare.add(convenienceFee);
        }

        String departureTime = orDefault(text(raw, "departureTime"), "00:00");
        String arrivalTime = orDefault(text(raw, "arrivalTime"), "00:00");
        String distance = orDefault(text(raw, "distance"), "---");

        String boardingPoint = firstNonEmpty(row.getBoardingPoint(), text(raw, "boardingPoint"), text(raw, "boardingStn"), fromStn);
        String boardingPointName = firstNonEmpty(text(raw, "boardingStnName"), text(raw, "fromStnName"), boardingPoint);
        String boardingTime = orDefault(boardingStationTime, departureTime);

        long cancelledCount = passengers.stream().filter(p -> isCancelledStatusValue(text(p, "currentStatus"))).count();

        String dbStatus = orEmpty(row.getIrctcBookingStatus()).toUpperCase(Locale.ROOT);
        boolean allCancelled = !passengers.isEmpty() && passengers.stream().allMatch(p -> isCancelledStatusValue(text(p, "currentStatus")));
        boolean hasCancelled = passengers.stream().anyMatch(p -> isCancelledStatusValue(text(p, "currentStatus")));
        String status = "PENDING";
        if (dbStatus.contains("PARTIALLY_CANCELLED") || (hasCancelled && !allCancelled)) {
            status = "PARTIALLY_CANCELLED";
        } else if (dbStatus.contains("CANCELLED") || allCancelled) {
            status = "CANCELLED";
        } else if (dbStatus.equals("SUCCESS") || dbStatus.equals("CNF") || dbStatus.equals("CONFIRMED")) {
            status = "SUCCESS";
        } else if (dbStatus.equals("FAILED")) {
            status = "FAILED";
        }

        BigDecimal pgCharges = nz(row.getPaymentFee()).add(nz(row.getPaymentFeeGst()));
        BigDecimal agentServiceCharge = nz(row.getAgentServiceCharge());
        BigDecimal paidAmount = nz(row.getPaidAmount());
        BigDecimal insuranceCharge = dec(text(raw, "travelInsuranceCharge")).add(dec(text(raw, "travelInsuranceServiceTax")));

        TicketData.FareDetails fareDetails = new TicketData.FareDetails(
                fmt2(ticketFare), fmt2(convenienceFee), fmt2(grandTotal), fmt2(insuranceCharge),
                fmt2(dec(text(raw, "cateringCharge"))), fmt2(pgCharges), fmt2(agentServiceCharge), fmt2(paidAmount));

        String bookingDate = firstNonEmpty(text(raw, "bookingDate"),
                row.getCreatedAt() != null ? row.getCreatedAt().toString() : null, "N/A");

        return new TicketData(pnr, reservationId, trainNo, trainName, journeyDate, bookingDate, displayJourneyDate,
                displayArrivalDate, boardingPointDate, fromStn, fromStnName, destStn, destStnName, travelClass, quota,
                (int) cancelledCount, passengers.size(), fareDetails, departureTime, arrivalTime, distance,
                raw.path("timeTableFlag").asInt(0), normalizeInfoMessages(raw.get("informationMessage")), boardingPoint,
                boardingPointName, boardingTime, passengers, status, raw);
    }

    // ---- QR payload ---------------------------------------------------------------------------------

    private String generateQrString(TicketData ticket) {
        String cancelledInfo = ticket.cancelledCount() > 0
                ? "CANCELLED: " + ticket.cancelledCount() + "/" + ticket.totalPassengers()
                : "";
        String boardingInfo = ticket.boardingPoint() != null && !ticket.boardingPoint().isEmpty()
                ? "Boarding: " + orDefault(ticket.boardingPointName(), ticket.boardingPoint())
                : "";
        BigDecimal agentCharge = dec(ticket.fareDetails().agentServiceCharge());
        BigDecimal paidAmt = dec(ticket.fareDetails().paidAmount());
        BigDecimal fullFare = paidAmt.signum() != 0 ? paidAmt : dec(ticket.fareDetails().grandTotal()).add(agentCharge);

        return "PNR:" + orDefault(ticket.pnr(), "N/A") + "\n"
                + "TXN ID:" + orDefault(ticket.reservationId(), "N/A") + "\n"
                + "STATUS:" + ticket.status() + " " + cancelledInfo + "\n"
                + "Train:" + ticket.trainNo() + " - " + ticket.trainName() + "\n"
                + "Journey:" + ticket.displayJourneyDate() + " " + orDefault(ticket.boardingTime(), ticket.departureTime()) + "\n"
                + "From:" + firstNonEmpty(ticket.boardingPointName(), ticket.fromStnName(), ticket.fromStn()) + " → To:"
                + orDefault(ticket.destStnName(), ticket.destStn()) + "\n"
                + boardingInfo + "\n"
                + "Class:" + ticket.travelClass() + "\n"
                + "Fare:₹" + fmt2(fullFare) + "\n"
                + "Agent Service Charge:₹" + fmt2(agentCharge);
    }

    // ---- HTML generation ---------------------------------------------------------------------------

    /**
     * Renders the ERS as XHTML. All dynamic values are HTML-escaped; no remote resource is referenced.
     *
     * @param ticket the normalised ticket
     * @return XHTML
     */
    public String generateTicketHtml(TicketData ticket) {
        String bookingTime = IST_SUFFIX.matcher(orEmpty(ticket.bookingDate())).replaceAll(" HRS");
        if (bookingTime.isEmpty()) {
            bookingTime = "N/A";
        }
        String qrImage = qrCodeGenerator.toPngDataUri(generateQrString(ticket));

        TicketData.FareDetails fares = ticket.fareDetails();
        BigDecimal baseTicketFare = dec(fares.ticketFare());
        BigDecimal convFee = dec(fares.convenienceFee());
        BigDecimal insurance = dec(fares.insurance());
        BigDecimal pgCharges = dec(fares.pgCharges());
        BigDecimal agentServiceCharge = dec(fares.agentServiceCharge());
        BigDecimal cateringCharge = dec(orDefault(fares.catering(), text(ticket.raw(), "cateringCharge")));
        BigDecimal displayTicketFareExcludingCatering = baseTicketFare.subtract(cateringCharge).max(BigDecimal.ZERO);

        String reservationId = orDefault(ticket.reservationId(), "-");
        String pnrNumber = orDefault(ticket.pnr(), "-");

        BigDecimal storedPaidAmount = dec(fares.paidAmount());
        BigDecimal computedTotal = baseTicketFare.add(convFee).add(insurance).add(agentServiceCharge).add(pgCharges);
        String totalFarePaid = fmt2(storedPaidAmount.signum() > 0 ? storedPaidAmount : computedTotal);

        JsonNode raw = ticket.raw();
        JsonNode gstData = raw.path("gstCharge");
        JsonNode gstDetailsDTO = raw.path("gstDetailsDTO");

        BigDecimal taxableAmt = dec(gstData.path("taxableAmt").asText("0"));
        boolean hasGstCharge = !gstData.path("invoiceNumber").asText("").isEmpty() && taxableAmt.signum() > 0;
        boolean hasGstRecipient = !gstDetailsDTO.path("gstIn").asText("").isEmpty();

        String invoiceNumber = gstData.path("invoiceNumber").asText("NA");
        String sacCode = gstData.path("sacCode").asText("NA");
        String gstinSupplier = gstData.path("gstinSuplier").asText("NA");
        String supplierAddress = gstData.path("suplierAddress").asText("NA");
        String cgstRate = gstData.path("cgstRate").asText("0");
        String sgstRate = gstData.path("sgstRate").asText("0");
        String ugstRate = gstData.path("ugstRate").asText("0");
        String igstRate = gstData.path("igstRate").asText("0");

        BigDecimal prsCgstAmt = dec(gstData.path("prsCgstCharge").asText("0"));
        BigDecimal prsSgstAmt = dec(gstData.path("prsSgstCharge").asText("0"));
        BigDecimal prsUgstAmt = dec(gstData.path("prsUgstCharge").asText("0"));
        BigDecimal prsIgstAmt = dec(gstData.path("prsIgstCharge").asText("0"));
        BigDecimal irctcCgstAmt = dec(gstData.path("irctcCgstCharge").asText("0"));
        BigDecimal irctcSgstAmt = dec(gstData.path("irctcSgstCharge").asText("0"));
        BigDecimal irctcUgstAmt = dec(gstData.path("irctcUgstCharge").asText("0"));
        BigDecimal irctcIgstAmt = dec(gstData.path("irctcIgstCharge").asText("0"));

        BigDecimal totalCgstAmt = prsCgstAmt.add(irctcCgstAmt);
        BigDecimal totalSgstUgstAmt = prsSgstAmt.add(prsUgstAmt).add(irctcSgstAmt).add(irctcUgstAmt);
        BigDecimal totalIgstAmt = prsIgstAmt.add(irctcIgstAmt);
        BigDecimal totalGstAmt = dec(gstData.path("totalPRSGst").asText("0")).add(dec(gstData.path("totalIrctcGst").asText("0")));

        String sgstUgstLabel = (prsUgstAmt.signum() > 0 || irctcUgstAmt.signum() > 0) ? "UGST" : "SGST";
        String sgstUgstRate = dec(ugstRate).signum() > 0 ? ugstRate : sgstRate;

        String placeOfSupply = !gstData.path("prsSuplierState").asText("").isEmpty()
                ? gstData.path("prsSuplierState").asText() + " (" + gstData.path("prsSuplierStateCode").asText("") + ")"
                : "NA";

        BigDecimal cateringChargeVal = dec(raw.path("cateringCharge").asText("0"));
        boolean anyPaxHasFood = ticket.passengerList().stream().anyMatch(p -> {
            String fc = firstNonEmpty(text(p, "foodChoice"), text(p, "passengerFoodChoice")).toUpperCase(Locale.ROOT);
            return !fc.isEmpty() && !fc.equals("D");
        });
        boolean isFoodAvailableOnTrain = cateringChargeVal.signum() > 0 || anyPaxHasFood;

        StringBuilder passengersRows = new StringBuilder();
        int idx = 0;
        for (JsonNode p : ticket.passengerList()) {
            idx++;
            passengersRows.append(buildPassengerRow(p, idx, isFoodAvailableOnTrain, ticket.status()));
        }

        boolean boardingDiffers = ticket.boardingPoint() != null && !ticket.boardingPoint().isEmpty()
                && !ticket.boardingPoint().equals(ticket.fromStn());
        String journeySection = boardingDiffers ? journeySectionDiffers(ticket) : journeySectionSame(ticket);

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\">\n  <head>\n    <meta charset=\"utf-8\" />\n")
                .append("    <title>ERS</title>\n")
                .append("    <style>\n").append(TicketConstants.CSS).append("\n    </style>\n  </head>\n  <body>\n")
                .append("    <div class=\"page\">\n      <div class=\"inner\">\n")
                .append("        <div class=\"title\">Electronic Reservation Slip (ERS)</div>\n\n")
                .append("        <div class=\"header-top\">\n          <div class=\"logo-row\">\n")
                .append("            <div class=\"logo-cell left\">Indian Railways</div>\n")
                .append("            <div class=\"logo-cell center\">").append(esc(agentName)).append("</div>\n")
                .append("            <div class=\"logo-cell right\">IRCTC e-Ticketing</div>\n")
                .append("          </div>\n        </div>\n\n")
                .append("        <div class=\"journey-strip\">\n          ").append(journeySection).append("\n        </div>\n\n")
                .append("        <div class=\"summary-grid\">\n          <table class=\"summary-table\">\n            <tr>\n")
                .append("              <td>\n                <div class=\"sum-label\">PNR</div>\n                <div class=\"sum-value sum-green\">").append(esc(pnrNumber)).append("</div>\n              </td>\n")
                .append("              <td>\n                <div class=\"sum-label\">Train No./ Name</div>\n                <div class=\"sum-value sum-green\">").append(esc(ticket.trainNo())).append(" / ").append(esc(ticket.trainName())).append("</div>\n              </td>\n")
                .append("              <td>\n                <div class=\"sum-label\">Class</div>\n                <div class=\"sum-value sum-green\">").append(esc(ticket.travelClass().equals("2S") ? "SECOND CLASS (2S)" : ticket.travelClass())).append("</div>\n              </td>\n")
                .append("            </tr>\n            <tr>\n")
                .append("              <td>\n                <div class=\"sum-label\">Quota</div>\n                <div class=\"sum-value\">").append(esc(ticket.quota().equals("GN") ? "GENERAL (GN)" : ticket.quota())).append("</div>\n              </td>\n")
                .append("              <td>\n                <div class=\"sum-label\">Distance</div>\n                <div class=\"sum-value\">").append(esc(ticket.distance())).append(" KM</div>\n              </td>\n")
                .append("              <td>\n                <div class=\"sum-label\">Ticket Printing Time</div>\n                <div class=\"sum-value\">").append(esc(bookingTime)).append("</div>\n              </td>\n")
                .append("            </tr>\n          </table>\n        </div>\n\n")
                .append("        <div class=\"section\">\n          <div class=\"section-title\">Passenger Details</div>\n")
                .append("          <table class=\"passenger-table\">\n            <thead>\n              <tr>\n")
                .append("                <th style=\"width:42px;\">#</th>\n                <th style=\"width:26%;\">Name</th>\n")
                .append("                <th class=\"center\" style=\"width:60px;\">Age</th>\n                <th class=\"center\" style=\"width:90px;\">Gender</th>\n")
                .append(isFoodAvailableOnTrain ? "                <th class=\"center\" style=\"min-width:180px;\">Food Choice</th>\n" : "")
                .append("                <th class=\"center\" style=\"padding-right:12px;\">Booking Status</th>\n")
                .append("                <th class=\"center\" style=\"padding-left:12px;\">Current Status</th>\n")
                .append("              </tr>\n            </thead>\n            <tbody>").append(passengersRows).append("</tbody>\n          </table>\n        </div>\n\n")
                .append("        <div class=\"divider\"></div>\n\n")
                .append("        <div class=\"acronyms\">\n          <div class=\"acronym-label\">Acronyms</div>\n")
                .append("          <div class=\"acronym-row\">\n            <div>RLWL : REMOTE LOCATION WAITLIST</div>\n")
                .append("            <div>RSWL : ROAD-SIDE WAITLIST</div>\n            <div>PQWL: POOLED QUOTA</div>\n          </div>\n")
                .append("          <div class=\"txn\">Transaction Id-(").append(esc(reservationId)).append(")</div>\n")
                .append("          <div class=\"slogan1\">IR recovers only 57% of cost of travel on an average.</div>\n")
                .append("          <div class=\"slogan2\">&#2349;&#2366;&#2352;&#2340;&#2368;&#2351; &#2352;&#2375;&#2354; &#2351;&#2366;&#2340;&#2381;&#2352;&#2366; &#2325;&#2368; &#2354;&#2366;&#2327;&#2340; &#2325;&#2366; &#2324;&#2360;&#2340;&#2344; &#2325;&#2375;&#2357;&#2354; 57% &#2357;&#2360;&#2370;&#2354; &#2325;&#2352;&#2340;&#2368; &#2361;&#2376;&#2404;</div>\n        </div>\n\n")
                .append("        <div class=\"payment-wrap\">\n          <div class=\"payment-left\">\n            <div class=\"payment-heading\">Payment Details</div>\n")
                .append("            <div class=\"pay-line\">Ticket Fare : ").append(esc(fmt(displayTicketFareExcludingCatering))).append("</div>\n")
                .append(cateringCharge.signum() > 0 ? "            <div class=\"pay-line\">Catering Charge : " + esc(fmt(cateringCharge)) + "</div>\n" : "")
                .append(insurance.signum() > 0 ? "            <div class=\"pay-line\">Travel Insurance Premium (Incl. of GST) : " + esc(fmt(insurance)) + "</div>\n" : "")
                .append("            <div class=\"pay-line\">IRCTC Convenience Fee (Incl. of GST) : ").append(esc(fmt(convFee))).append("</div>\n")
                .append("            <div class=\"pay-line\">Agent Service Charge : ").append(esc(fmt(agentServiceCharge))).append("</div>\n")
                .append("            <div class=\"pay-line\">Payment Gateway Charges (Incl. of GST) : ").append(esc(fmt(pgCharges))).append("</div>\n")
                .append("            <div class=\"pay-line\">Net Payable Amount : ").append(esc(totalFarePaid)).append("</div>\n          </div>\n")
                .append("          <div class=\"qr-side\">\n            <img src=\"").append(qrImage).append("\" alt=\"QR Code\" />\n          </div>\n        </div>\n\n")
                .append("        <div class=\"bold-note-block\">\n          <div class=\"bold-note\">IRCTC Convenience Fee &amp; Agent Service Charges are charged per e-ticket irrespective of no. of passengers on the ticket.</div>\n")
                .append(ticket.timeTableFlag() != 1 ? "          <div class=\"bold-note\">* The printed Departure and Arrival Times are liable to change. Please check correct departure, arrival from Railway Station Enquiry or Dial 139 or SMS RAIL to 139</div>\n" : "")
                .append("        </div>\n\n")
                .append("        <div class=\"agent-section\">\n          <div class=\"agent-title\">Agent Details</div>\n")
                .append("          <div class=\"agent-line\">Principal Agent Name : <span class=\"agent-name\">").append(esc(agentName)).append("</span></div>\n")
                .append("          <div class=\"agent-line\">Customer care Email : ").append(esc(supportEmail)).append(" &#160;&#160;&#160;&#160;&#160; Customer Care Contact : ").append(esc(supportPhone)).append("</div>\n        </div>\n\n")
                .append("        <div class=\"idproof\">\n          Prescribed original ID proof is required while travelling along with SMS/ VRM/ ERS otherwise will be treated as without ticket and penalized as per Railway Rules.\n        </div>\n\n")
                .append("        <div class=\"gst-section\">\n          <div class=\"gst-title\">Indian Railways GST Details</div>\n")
                .append("          <div class=\"gst-double\">\n            <div>Invoice Number : ").append(esc(hasGstCharge ? invoiceNumber : "NA")).append("</div>\n")
                .append("            <div>Address : ").append(esc(hasGstCharge ? supplierAddress : "NA")).append("</div>\n          </div>\n")
                .append("          <div class=\"gst-sub\">Supplier Information</div>\n          <div class=\"gst-double\">\n")
                .append("            <div>HSN code : ").append(esc(hasGstCharge ? sacCode : "NA")).append("</div>\n")
                .append("            <div>GSTIN : ").append(esc(hasGstCharge ? gstinSupplier : "NA")).append("</div>\n          </div>\n")
                .append("          <div class=\"gst-sub\">Recipient Information</div>\n")
                .append("          <div class=\"gst-line\">GSTIN : ").append(esc(hasGstRecipient ? orDefault(gstDetailsDTO.path("gstIn").asText(), "NA") : "NA")).append("</div>\n")
                .append("          <div class=\"gst-double\">\n            <div>Name : ").append(esc(hasGstRecipient ? orDefault(gstDetailsDTO.path("nameOnGst").asText(), "NA") : "NA")).append("</div>\n")
                .append("            <div>Address : ").append(esc(hasGstRecipient ? recipientAddress(gstDetailsDTO) : "NA")).append("</div>\n          </div>\n")
                .append(hasGstRecipient
                        ? "          <div class=\"gst-triple\">\n            <div>City : " + esc(orDefault(gstDetailsDTO.path("city").asText(), "NA"))
                        + "</div>\n            <div>State : " + esc(orDefault(gstDetailsDTO.path("state").asText(), "NA"))
                        + "</div>\n            <div>PIN : " + esc(orDefault(gstDetailsDTO.path("pin").asText(), "NA")) + "</div>\n          </div>\n"
                        : "")
                .append("          <div class=\"gst-line\">Taxable Value : ").append(hasGstCharge ? fmt1(taxableAmt) : "0.0").append("</div>\n        </div>\n\n")
                .append("        <div class=\"divider\"></div>\n\n")
                .append("        <div class=\"gst-section\" style=\"padding-top:12px;\">\n")
                .append("          <div class=\"gst-double\">\n            <div>CGST Rate : ").append(esc(hasGstCharge ? cgstRate : "0.0")).append("%</div>\n")
                .append("            <div>CGST Amount : ").append(hasGstCharge ? fmt2(totalCgstAmt) : "0.00").append("</div>\n          </div>\n")
                .append("          <div class=\"gst-double\">\n            <div>SGST/").append(sgstUgstLabel).append(" Rate : ").append(esc(hasGstCharge ? sgstUgstRate : "0.0")).append("%</div>\n")
                .append("            <div>SGST/").append(sgstUgstLabel).append(" Amount : ").append(hasGstCharge ? fmt2(totalSgstUgstAmt) : "0.00").append("</div>\n          </div>\n")
                .append("          <div class=\"gst-double\">\n            <div>IGST Rate : ").append(esc(hasGstCharge ? igstRate : "0.0")).append("%</div>\n")
                .append("            <div>IGST Amount : ").append(hasGstCharge ? fmt2(totalIgstAmt) : "0.00").append("</div>\n          </div>\n")
                .append("          <div class=\"gst-double gst-bold\" style=\"margin-top:8px;\">\n            <div>Total tax : ").append(hasGstCharge ? fmt2(totalGstAmt) : "0.00").append("</div>\n            <div></div>\n          </div>\n")
                .append("          <div class=\"gst-double gst-bold\">\n            <div>Place of Supply : ").append(esc(hasGstCharge ? placeOfSupply : "NA")).append("</div>\n")
                .append("            <div>State Code/Name of Supplier: ").append(esc(hasGstCharge ? orDefault(gstData.path("prsSuplierStateCode").asText(), "NA") : "NA")).append("</div>\n          </div>\n        </div>\n\n")
                .append(TicketConstants.INSTRUCTIONS_AND_BANNERS)
                .append("      </div>\n    </div>\n  </body>\n</html>");

        return html.toString();
    }

    private String recipientAddress(JsonNode gstDetailsDTO) {
        List<String> parts = new ArrayList<>();
        for (String f : new String[] {"flat", "street", "area"}) {
            String v = gstDetailsDTO.path(f).asText("");
            if (!v.isEmpty()) {
                parts.add(v);
            }
        }
        return parts.isEmpty() ? "NA" : String.join(", ", parts);
    }

    private String buildPassengerRow(JsonNode p, int serial, boolean isFoodAvailableOnTrain, String ticketStatus) {
        String bookingStatusStr = orDefault(text(p, "bookingStatus"), "CNF");
        String currentStatusStr = orDefault(text(p, "currentStatus"), "CNF");

        String bookingBerthCode = orEmpty(text(p, "bookingBerthCode"));
        String currentBerthCode = orDefault(text(p, "currentBerthCode"), bookingBerthCode);

        boolean currentBerthValid = hasText(p, "currentCoachId") && hasText(p, "currentBerthNo") && !"0".equals(text(p, "currentBerthNo"));
        boolean bookingBerthValid = hasText(p, "bookingCoachId") && hasText(p, "bookingBerthNo") && !"0".equals(text(p, "bookingBerthNo"));
        boolean isCancelled = isCancelledStatusValue(currentStatusStr) || "CANCELLED".equals(ticketStatus);
        boolean isWL = currentStatusStr.endsWith("WL") || currentStatusStr.startsWith("WL");
        boolean isRAC = currentStatusStr.equals("RAC");

        String displayCurrentStatus = currentStatusStr;
        if (isCancelled) {
            displayCurrentStatus = "Cancelled";
        } else if (isWL) {
            displayCurrentStatus = currentStatusStr + "/" + orDefault(text(p, "currentBerthNo"), orDefault(text(p, "bookingBerthNo"), ""));
        } else if (isRAC) {
            displayCurrentStatus = "RAC/" + orEmpty(text(p, "currentBerthNo"));
        } else if (currentBerthValid) {
            displayCurrentStatus = "CNF/" + text(p, "currentCoachId") + "/" + text(p, "currentBerthNo") + (!currentBerthCode.isEmpty() ? "/" + currentBerthCode : "");
        } else if (bookingBerthValid) {
            displayCurrentStatus = "CNF/" + text(p, "bookingCoachId") + "/" + text(p, "bookingBerthNo") + (!bookingBerthCode.isEmpty() ? "/" + bookingBerthCode : "");
        }

        String displayBookingStatus = bookingStatusStr;
        boolean isWLBooking = bookingStatusStr.endsWith("WL") || bookingStatusStr.startsWith("WL");
        if (bookingBerthValid) {
            displayBookingStatus = (bookingStatusStr.startsWith("CNF") ? "CNF" : bookingStatusStr) + "/" + text(p, "bookingCoachId") + "/" + text(p, "bookingBerthNo") + (!bookingBerthCode.isEmpty() ? "/" + bookingBerthCode : "");
        } else if (isWLBooking && hasText(p, "bookingBerthNo") && !"0".equals(text(p, "bookingBerthNo"))) {
            displayBookingStatus = bookingStatusStr + "/" + text(p, "bookingBerthNo");
        }

        String foodCode = firstNonEmpty(text(p, "foodChoice"), text(p, "passengerFoodChoice")).toUpperCase(Locale.ROOT);
        String foodChoice = !foodCode.isEmpty() && !foodCode.equals("D") ? getFoodLabel(foodCode) : "";

        return "\n      <tr>\n"
                + "        <td class=\"center serial\">" + serial + ".</td>\n"
                + "        <td class=\"namecol\">" + esc(firstNonEmpty(text(p, "passengerName"), text(p, "name"))) + "</td>\n"
                + "        <td class=\"center\">" + esc(text(p, "passengerAge")) + "</td>\n"
                + "        <td class=\"center\">" + esc(text(p, "passengerGender")) + "</td>\n"
                + (isFoodAvailableOnTrain ? "        <td class=\"center\">" + esc(foodChoice) + "</td>\n" : "")
                + "        <td class=\"center\" style=\"padding-right:12px;\">" + esc(displayBookingStatus) + "</td>\n"
                + "        <td class=\"center\" style=\"padding-left:12px;\">" + esc(displayCurrentStatus) + "</td>\n"
                + "      </tr>";
    }

    private String journeySectionDiffers(TicketData ticket) {
        return "<table class=\"journey-table\">\n      <tr>\n"
                + "        <td style=\"width: 30%; text-align: left; vertical-align: bottom; padding: 0;\">\n"
                + "          <div class=\"journey-label\">Booked From</div>\n"
                + "          <div class=\"station-main\">" + esc(orDefault(ticket.fromStnName(), ticket.fromStn())) + " (" + esc(ticket.fromStn()) + ")</div>\n"
                + "          <div class=\"time-line\">Start Date " + esc(formatDateForDisplay(ticket.displayJourneyDate())) + "</div>\n        </td>\n"
                + "        <td style=\"width: 40%; text-align: center; vertical-align: middle; padding: 0;\">\n"
                + "          <div class=\"boarding-arrow\">Boarding At &gt;&gt;</div>\n"
                + "          <div class=\"station-main\" style=\"font-size: 15px; margin-bottom: 4px;\">" + esc(orDefault(ticket.boardingPointName(), ticket.fromStnName())) + " (" + esc(ticket.boardingPoint()) + ")</div>\n"
                + (ticket.timeTableFlag() != 1
                ? "          <div class=\"time-line\" style=\"font-size: 14px;\">Departure* " + esc(orDefault(ticket.boardingTime(), ticket.departureTime())) + " " + esc(formatDateForDisplay(orDefault(ticket.boardingPointDate(), ticket.displayJourneyDate()))) + "</div>\n"
                : "          <div class=\"time-line\" style=\"font-size: 14px;\">Departure* N.A.</div>\n")
                + "        </td>\n        <td style=\"width: 30%; text-align: right; vertical-align: bottom; padding: 0;\">\n"
                + "          <div class=\"journey-label\">To</div>\n"
                + "          <div class=\"station-main\">" + esc(orDefault(ticket.destStnName(), ticket.destStn())) + " (" + esc(ticket.destStn()) + ")</div>\n"
                + (ticket.timeTableFlag() != 1
                ? "          <div class=\"time-line\">Arrival* " + esc(ticket.arrivalTime()) + " " + esc(formatDateForDisplay(ticket.displayArrivalDate())) + "</div>\n"
                : "          <div class=\"time-line\">Arrival* N.A.</div>\n")
                + "        </td>\n      </tr>\n    </table>";
    }

    private String journeySectionSame(TicketData ticket) {
        StringBuilder infoBlock = new StringBuilder();
        if (!ticket.informationMessage().isEmpty()) {
            infoBlock.append("          <div class=\"info-message-block\" style=\"padding: 4px 12px; font-size: 15px; font-weight: bold; color: #000;\">");
            for (String msg : ticket.informationMessage()) {
                infoBlock.append("<div>").append(esc(msg)).append("</div>");
            }
            infoBlock.append("</div>\n");
        }
        return "<table class=\"journey-table\">\n      <tr>\n        <td class=\"from\">\n"
                + "          <div class=\"journey-label\">Boarding From</div>\n"
                + "          <div class=\"station-main\">" + esc(firstNonEmpty(ticket.boardingPointName(), ticket.fromStnName(), ticket.fromStn())) + " (" + esc(orDefault(ticket.boardingPoint(), ticket.fromStn())) + ")</div>\n"
                + (ticket.timeTableFlag() != 1
                ? "          <div class=\"time-line\">Departure* " + esc(orDefault(ticket.boardingTime(), ticket.departureTime())) + " " + esc(formatDateForDisplay(orDefault(ticket.boardingPointDate(), ticket.displayJourneyDate()))) + "</div>\n"
                : "          <div class=\"time-line\">Departure* N.A.</div>\n")
                + infoBlock
                + "        </td>\n        <td class=\"mid\"><span class=\"journey-arrow\">&gt;&gt;</span></td>\n        <td class=\"to\">\n"
                + "          <div class=\"journey-label\">To</div>\n"
                + "          <div class=\"station-main\">" + esc(orDefault(ticket.destStnName(), ticket.destStn())) + " (" + esc(ticket.destStn()) + ")</div>\n"
                + (ticket.timeTableFlag() != 1
                ? "          <div class=\"time-line\">Arrival* " + esc(ticket.arrivalTime()) + " " + esc(formatDateForDisplay(ticket.displayArrivalDate())) + "</div>\n"
                : "          <div class=\"time-line\">Arrival* N.A.</div>\n")
                + "        </td>\n      </tr>\n    </table>";
    }

    // ---- helpers ---------------------------------------------------------------------------------------

    /**
     * HTML-escapes a dynamic value and drops characters that are illegal in XML, so the result is safe to
     * place in element text or a quoted attribute of the XHTML page.
     *
     * @param value any text, may be null
     * @return escaped text, empty for null
     */
    static String esc(String value) {
        if (value == null) {
            return "";
        }
        return HtmlUtils.htmlEscape(XML_INVALID.matcher(value).replaceAll(""), "UTF-8");
    }

    private static String getFoodLabel(String code) {
        if (code == null || code.isEmpty()) {
            return "";
        }
        String v = TicketConstants.FOOD_LABEL.get(code);
        return v != null ? v : code;
    }

    private static boolean isCancelledStatusValue(String status) {
        String n = orEmpty(status).trim().toUpperCase(Locale.ROOT);
        return n.equals("CAN") || n.equals("CANCELLED") || n.startsWith("CAN/");
    }

    private static String formatDateToYMD(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        if (str.matches("^\\d{4}-\\d{2}-\\d{2}.*")) {
            return str.substring(0, Math.min(10, str.length()));
        }
        Matcher ddmmyyyy = DDMMYYYY.matcher(str);
        if (ddmmyyyy.find()) {
            return ddmmyyyy.group(3) + "-" + ddmmyyyy.group(2) + "-" + ddmmyyyy.group(1);
        }
        if (str.matches("^\\d{8}$")) {
            return str.substring(0, 4) + "-" + str.substring(4, 6) + "-" + str.substring(6, 8);
        }
        int spaceIdx = str.indexOf(' ');
        return spaceIdx == -1 ? str : str.substring(0, spaceIdx);
    }

    private static String formatDateForDisplay(String str) {
        String normalized = formatDateToYMD(str);
        if (normalized.isEmpty() || !normalized.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            return normalized;
        }
        String[] p = normalized.split("-");
        return p[2] + "-" + p[1] + "-" + p[0];
    }

    private static List<String> normalizeInfoMessages(JsonNode value) {
        List<String> out = new ArrayList<>();
        if (value == null || value.isNull()) {
            return out;
        }
        if (value.isArray()) {
            for (JsonNode item : value) {
                String s = normalizeInfoItem(item);
                if (s != null && !s.isEmpty()) {
                    out.add(s);
                }
            }
            return out;
        }
        if (value.isObject()) {
            String s = normalizeInfoItem(value);
            if (s != null && !s.isEmpty()) {
                out.add(s);
            }
            return out;
        }
        String msg = value.asText("").trim();
        if (!msg.isEmpty()) {
            out.add(msg);
        }
        return out;
    }

    private static String normalizeInfoItem(JsonNode item) {
        if (item == null || item.isNull()) {
            return "";
        }
        if (item.isTextual()) {
            return item.asText().trim();
        }
        if (item.isObject()) {
            if (item.has("message") && item.get("message").isTextual() && !item.get("message").asText().trim().isEmpty()) {
                return item.get("message").asText().trim();
            }
            StringBuilder sb = new StringBuilder();
            item.fields().forEachRemaining(e -> {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append(e.getKey()).append(": ").append(e.getValue().asText());
            });
            return sb.toString().trim();
        }
        return item.asText("").trim();
    }

    private JsonNode parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.get(field);
        return (v == null || v.isNull()) ? null : v.asText();
    }

    private static boolean hasText(JsonNode node, String field) {
        String t = text(node, field);
        return t != null && !t.isEmpty();
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String orDefault(String s, String def) {
        return (s == null || s.isEmpty()) ? def : s;
    }

    private static String firstNonEmpty(String... vals) {
        for (String v : vals) {
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return "";
    }

    private static BigDecimal dec(String s) {
        if (s == null || s.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(s.trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private static String fmt2(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String fmt1(BigDecimal v) {
        return v.setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    /** Whole numbers without decimals, everything else with two. */
    private static String fmt(BigDecimal n) {
        BigDecimal scaled = n.setScale(2, RoundingMode.HALF_UP);
        return scaled.stripTrailingZeros().scale() <= 0 ? scaled.setScale(0, RoundingMode.HALF_UP).toPlainString() : scaled.toPlainString();
    }
}
