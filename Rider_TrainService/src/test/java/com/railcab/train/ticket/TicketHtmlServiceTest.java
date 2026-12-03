package com.railcab.train.ticket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketHtmlServiceTest {

    private final TicketHtmlService service = new TicketHtmlService(new ObjectMapper(), new TicketQrCodeGenerator(),
            "Agent <Co>", "care@example.com", "999");

    private static final String RICH_RAW = "{\"txnId\":\"R9\",\"pnrNumber\":\"P9\",\"trainNumber\":\"11111\",\"trainName\":\"RAW NAME\","
            + "\"journeyDate\":\"03-11-2026\",\"destArrvDate\":\"04-11-2026 05:30:00\",\"boardingDate\":\"03-11-2026 22:15:00\","
            + "\"fromStnName\":\"From N\",\"boardingStnName\":\"Board N\",\"destStnName\":\"Dest N\",\"class\":\"2S\",\"quota\":\"TQ\","
            + "\"totalFare\":\"1000\",\"serviceChargeTotal\":\"20\",\"totalCollectibleAmount\":\"1100\","
            + "\"travelInsuranceCharge\":\"10\",\"travelInsuranceServiceTax\":\"2\",\"cateringCharge\":\"50\","
            + "\"departureTime\":\"22:00\",\"arrivalTime\":\"05:30\",\"distance\":\"900\",\"bookingDate\":\"03-11-2026 10:00:00 IST\","
            + "\"informationMessage\":[{\"message\":\"Run late\"},\"plain\",{\"a\":1,\"b\":\"x\"},null],"
            + "\"psgnDtlList\":["
            + "{\"passengerName\":\"A\",\"passengerAge\":30,\"passengerGender\":\"M\",\"bookingStatus\":\"CNF\",\"currentStatus\":\"CNF\","
            + "\"bookingCoachId\":\"S1\",\"bookingBerthNo\":\"12\",\"bookingBerthCode\":\"LB\",\"currentCoachId\":\"S2\","
            + "\"currentBerthNo\":\"15\",\"currentBerthCode\":\"UB\",\"foodChoice\":\"v\"},"
            + "{\"name\":\"B\",\"currentStatus\":\"WL5\",\"bookingStatus\":\"WL5\",\"bookingBerthNo\":\"7\"},"
            + "{\"passengerName\":\"C\",\"currentStatus\":\"RAC\",\"currentBerthNo\":\"3\",\"bookingStatus\":\"RAC\"},"
            + "{\"passengerName\":\"D\",\"currentStatus\":\"CAN\"},"
            + "{\"passengerName\":\"E\",\"bookingCoachId\":\"B1\",\"bookingBerthNo\":\"9\",\"currentStatus\":\"CNF\"}],"
            + "\"gstCharge\":{\"invoiceNumber\":\"INV9\",\"taxableAmt\":\"200\",\"sacCode\":\"9987\",\"gstinSuplier\":\"GS1\","
            + "\"suplierAddress\":\"Addr\",\"cgstRate\":\"2.5\",\"sgstRate\":\"2.5\",\"ugstRate\":\"0\",\"igstRate\":\"5\","
            + "\"prsCgstCharge\":\"1\",\"irctcCgstCharge\":\"2\",\"prsUgstCharge\":\"3\",\"irctcSgstCharge\":\"4\","
            + "\"prsIgstCharge\":\"5\",\"totalPRSGst\":\"10\",\"totalIrctcGst\":\"6\",\"prsSuplierState\":\"Delhi\","
            + "\"prsSuplierStateCode\":\"07\"},"
            + "\"gstDetailsDTO\":{\"gstIn\":\"G123\",\"nameOnGst\":\"Acme\",\"flat\":\"F1\",\"street\":\"St\",\"area\":\"\","
            + "\"city\":\"C\",\"state\":\"S\",\"pin\":\"560001\"}}";

    private static TrainBooking row(String raw) {
        TrainBooking b = new TrainBooking();
        b.setBookingResponse(raw);
        return b;
    }

    @Test
    void richBookingIsNormalisedFromTheRawResponse() {
        TrainBooking b = row(RICH_RAW);
        b.setFromStn("FROM");
        b.setToStn("DEST");
        b.setBoardingPoint("BOARD");
        b.setPaymentFee(new BigDecimal("3"));
        b.setPaymentFeeGst(new BigDecimal("0.54"));
        b.setAgentServiceCharge(new BigDecimal("10"));
        b.setPaidAmount(new BigDecimal("1200"));

        TicketData t = service.normalizeTrainBooking(b);

        assertThat(t.pnr()).isEqualTo("P9");
        assertThat(t.reservationId()).isEqualTo("R9");
        assertThat(t.trainNo()).isEqualTo("11111");
        assertThat(t.trainName()).isEqualTo("RAW NAME");
        assertThat(t.displayJourneyDate()).isEqualTo("2026-11-03");
        assertThat(t.displayArrivalDate()).isEqualTo("2026-11-04");
        assertThat(t.boardingPointDate()).isEqualTo("2026-11-03");
        assertThat(t.boardingTime()).isEqualTo("22:15");
        assertThat(t.fromStnName()).isEqualTo("From N");
        assertThat(t.destStnName()).isEqualTo("Dest N");
        assertThat(t.travelClass()).isEqualTo("2S");
        assertThat(t.quota()).isEqualTo("TQ");
        assertThat(t.fareDetails().ticketFare()).isEqualTo("1000.00");
        assertThat(t.fareDetails().convenienceFee()).isEqualTo("20.00");
        assertThat(t.fareDetails().grandTotal()).isEqualTo("1100.00");
        assertThat(t.fareDetails().insurance()).isEqualTo("12.00");
        assertThat(t.fareDetails().catering()).isEqualTo("50.00");
        assertThat(t.fareDetails().pgCharges()).isEqualTo("3.54");
        assertThat(t.fareDetails().agentServiceCharge()).isEqualTo("10.00");
        assertThat(t.fareDetails().paidAmount()).isEqualTo("1200.00");
        assertThat(t.informationMessage()).containsExactly("Run late", "plain", "a: 1 | b: x");
        assertThat(t.totalPassengers()).isEqualTo(5);
        assertThat(t.cancelledCount()).isEqualTo(1);
        assertThat(t.status()).isEqualTo("PARTIALLY_CANCELLED");
        assertThat(t.bookingDate()).startsWith("03-11-2026");
    }

    @Test
    void richTicketRendersEverySection() {
        TrainBooking b = row(RICH_RAW);
        b.setFromStn("FROM");
        b.setToStn("DEST");
        b.setBoardingPoint("BOARD");
        String out = service.generateTicketHtml(service.normalizeTrainBooking(b));

        assertThat(out).contains("Agent &lt;Co&gt;").doesNotContain("Agent <Co>")
                .contains("Booked From").contains("Boarding At")
                .contains("SECOND CLASS (2S)").doesNotContain("GENERAL (GN)")
                .contains("03-11-2026 10:00:00 HRS")
                .contains("Food Choice").contains("Veg")
                .contains("CNF/S1/12/LB").contains("CNF/S2/15/UB").contains("WL5/7").contains("RAC/3")
                .contains("Cancelled").contains("CNF/B1/9")
                .contains("Catering Charge : 50").contains("Travel Insurance Premium (Incl. of GST) : 12")
                .contains("Invoice Number : INV9").contains("HSN code : 9987").contains("GSTIN : GS1")
                .contains("GSTIN : G123").contains("Name : Acme").contains("Address : F1, St")
                .contains("City : C").contains("State : S").contains("PIN : 560001")
                .contains("Taxable Value : 200.0").contains("CGST Rate : 2.5%").contains("CGST Amount : 3.00")
                .contains("SGST/UGST Rate : 2.5%").contains("SGST/UGST Amount : 7.00")
                .contains("IGST Rate : 5%").contains("IGST Amount : 5.00").contains("Total tax : 16.00")
                .contains("Place of Supply : Delhi (07)")
                .contains("liable to change")
                .contains("data:image/png;base64,");
    }

    @Test
    void sameBoardingStationShowsInfoMessagesAndHonoursTimetableFlag() {
        TrainBooking b = row("{\"timeTableFlag\":1,\"informationMessage\":\"Plain text msg\",\"passengerList\":["
                + "{\"passengerName\":\"Z\",\"currentStatus\":\"CNF\",\"bookingStatus\":\"CNF\",\"passengerFoodChoice\":\"d\"}]}");
        b.setFromStn("SBC");
        b.setToStn("NDLS");
        b.setBoardingPoint("SBC");
        b.setJourneyDate(LocalDate.of(2026, 11, 3));
        b.setTrainNo("12627");
        b.setIrctcBookingStatus("CONFIRMED");

        TicketData t = service.normalizeTrainBooking(b);
        String out = service.generateTicketHtml(t);

        assertThat(t.status()).isEqualTo("SUCCESS");
        assertThat(t.informationMessage()).containsExactly("Plain text msg");
        assertThat(t.trainName()).isEqualTo("Train 12627");
        assertThat(out).contains("Boarding From").contains("Plain text msg").contains("Departure* N.A.")
                .contains("Arrival* N.A.").doesNotContain("liable to change").doesNotContain("Food Choice")
                .doesNotContain("Booked From");
    }

    @Test
    void minimalBookingStillRenders() {
        TicketData t = service.normalizeTrainBooking(new TrainBooking());
        String out = service.generateTicketHtml(t);

        assertThat(t.status()).isEqualTo("PENDING");
        assertThat(t.travelClass()).isEqualTo("SL");
        assertThat(t.quota()).isEqualTo("GN");
        assertThat(t.distance()).isEqualTo("---");
        assertThat(t.departureTime()).isEqualTo("00:00");
        assertThat(t.bookingDate()).isEqualTo("N/A");
        assertThat(out).contains("GENERAL (GN)").contains("Ticket Printing Time").contains("N/A");
    }

    @Test
    void unparsableBookingResponseIsTreatedAsEmpty() {
        assertThat(service.normalizeTrainBooking(row("not json")).totalPassengers()).isZero();
        assertThat(service.normalizeTrainBooking(row("  ")).totalPassengers()).isZero();
    }

    @Test
    void statusIsDerivedFromRowAndPassengers() {
        assertThat(statusOf("PARTIALLY_CANCELLED", "{}")).isEqualTo("PARTIALLY_CANCELLED");
        assertThat(statusOf("CANCELLED", "{}")).isEqualTo("CANCELLED");
        assertThat(statusOf("cnf", "{}")).isEqualTo("SUCCESS");
        assertThat(statusOf("SUCCESS", "{}")).isEqualTo("SUCCESS");
        assertThat(statusOf("FAILED", "{}")).isEqualTo("FAILED");
        assertThat(statusOf("WHATEVER", "{}")).isEqualTo("PENDING");
        assertThat(statusOf(null, "{\"psgnDtlList\":[{\"currentStatus\":\"CAN\"},{\"currentStatus\":\"cancelled\"}]}"))
                .isEqualTo("CANCELLED");
        assertThat(statusOf("SUCCESS", "{\"passengerList\":[{\"currentStatus\":\"CAN/12\"},{\"currentStatus\":\"CNF\"}]}"))
                .isEqualTo("PARTIALLY_CANCELLED");
    }

    private String statusOf(String dbStatus, String raw) {
        TrainBooking b = row(raw);
        b.setIrctcBookingStatus(dbStatus);
        return service.normalizeTrainBooking(b).status();
    }

    @Test
    void cancelledTicketMarksEveryPassengerCancelled() {
        TrainBooking b = row("{\"psgnDtlList\":[{\"passengerName\":\"Q\",\"currentStatus\":\"CNF\"}]}");
        b.setIrctcBookingStatus("CANCELLED");
        assertThat(service.generateTicketHtml(service.normalizeTrainBooking(b))).contains("Cancelled");
    }

    @Test
    void journeyDatesAcceptSeveralFormats() {
        assertThat(journeyOf("2026-11-03T00:00:00")).isEqualTo("2026-11-03");
        assertThat(journeyOf("20261103")).isEqualTo("2026-11-03");
        assertThat(journeyOf("03-11-2026")).isEqualTo("2026-11-03");
        assertThat(journeyOf("3 Nov 2026")).isEqualTo("3");
        assertThat(journeyOf("garbage")).isEqualTo("garbage");
        assertThat(service.normalizeTrainBooking(row("{}")).displayJourneyDate()).isEmpty();
    }

    private String journeyOf(String date) {
        return service.normalizeTrainBooking(row("{\"journeyDate\":\"" + date + "\"}")).displayJourneyDate();
    }

    @Test
    void fareFallsBackToRowValuesAndComputesTotals() {
        TrainBooking b = row("{\"wpServiceCharge\":\"5\",\"wpServiceTax\":\"1\"}");
        b.setTicketFare(new BigDecimal("300"));
        TicketData t = service.normalizeTrainBooking(b);
        assertThat(t.fareDetails().ticketFare()).isEqualTo("300.00");
        assertThat(t.fareDetails().convenienceFee()).isEqualTo("6.00");
        assertThat(t.fareDetails().grandTotal()).isEqualTo("306.00");

        TrainBooking c = row("{\"totalAmount\":\"77\"}");
        c.setIrctcServiceCharge(new BigDecimal("9"));
        c.setCreatedAt(OffsetDateTime.parse("2030-01-01T10:00:00Z"));
        TicketData tc = service.normalizeTrainBooking(c);
        assertThat(tc.fareDetails().convenienceFee()).isEqualTo("9.00");
        assertThat(tc.fareDetails().grandTotal()).isEqualTo("77.00");
        assertThat(tc.bookingDate()).startsWith("2030-01-01");
    }

    @Test
    void rowFieldsWinAndAlternateRawKeysAreUsed() {
        TrainBooking b = row("{\"reservationID\":\"RID\",\"trainNo\":\"22222\",\"boardingStn\":\"BS\",\"boardingStnName\":\"BSN\","
                + "\"resvnUptoStn\":\"UP\",\"resvnUptoStnName\":\"UPN\",\"journeyClass\":\"1A\",\"journeyQuota\":\"LD\",\"arrivalDate\":\"20261105\"}");
        TicketData t = service.normalizeTrainBooking(b);
        assertThat(t.reservationId()).isEqualTo("RID");
        assertThat(t.trainNo()).isEqualTo("22222");
        assertThat(t.fromStn()).isEqualTo("BS");
        assertThat(t.fromStnName()).isEqualTo("BSN");
        assertThat(t.destStn()).isEqualTo("UP");
        assertThat(t.destStnName()).isEqualTo("UPN");
        assertThat(t.travelClass()).isEqualTo("1A");
        assertThat(t.quota()).isEqualTo("LD");
        assertThat(t.displayArrivalDate()).isEqualTo("2026-11-05");
        assertThat(t.boardingPoint()).isEqualTo("BS");

        TrainBooking c = row("{\"reservationId\":\"RR\"}");
        c.setTransactionId("TX");
        assertThat(service.normalizeTrainBooking(c).reservationId()).isEqualTo("RR");
        TrainBooking d = row("{}");
        d.setTransactionId("TX");
        assertThat(service.normalizeTrainBooking(d).reservationId()).isEqualTo("TX");
    }

    @Test
    void gstSectionFallsBackToNaWhenAbsent() {
        TicketData t = service.normalizeTrainBooking(row("{\"psgnDtlList\":[{\"passengerName\":\"P\",\"currentStatus\":\"CNF\","
                + "\"bookingStatus\":\"CNF\",\"currentCoachId\":\"S1\",\"currentBerthNo\":\"0\",\"passengerFoodChoice\":\"x\"}],"
                + "\"gstDetailsDTO\":{\"gstIn\":\"G1\"}}"));
        String out = service.generateTicketHtml(t);
        assertThat(out).contains("Invoice Number : NA").contains("Taxable Value : 0.0").contains("CGST Amount : 0.00")
                .contains("Name : NA").contains("Address : NA").contains("GSTIN : G1").contains("Place of Supply : NA");
        // Unknown food code is shown as the code itself.
        assertThat(out).contains(">X<");
    }

    @Test
    void escapesMarkupAndDropsIllegalXmlCharacters() {
        assertThat(TicketHtmlService.esc(null)).isEmpty();
        assertThat(TicketHtmlService.esc("a\u0001b<c>&\"")).isEqualTo("ab&lt;c&gt;&amp;&quot;");
    }

    @Test
    void generateHtmlHandlesTicketWithNoPassengerDetail() {
        TicketData t = service.normalizeTrainBooking(row("{\"psgnDtlList\":[{\"currentStatus\":\"CNF\",\"currentCoachId\":\"C1\","
                + "\"currentBerthNo\":\"4\"},{\"currentStatus\":\"RLWL\",\"bookingStatus\":\"RLWL\"}]}"));
        String out = service.generateTicketHtml(t);
        assertThat(out).contains("CNF/C1/4").contains("RLWL/");
        assertThat(List.of(t.passengerList().size())).containsExactly(2);
    }

    @Test
    void qrGeneratorFailsWithTypedErrorWhenContentTooLarge() {
        TicketQrCodeGenerator qr = new TicketQrCodeGenerator();
        assertThat(qr.toPngDataUri("hello")).startsWith("data:image/png;base64,");
        String huge = "x".repeat(8000);
        assertThatThrownBy(() -> qr.toPngDataUri(huge)).isInstanceOf(TrainException.class)
                .hasMessageContaining("QR code");
    }
}
