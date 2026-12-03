package com.railcab.train.ticket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TicketTest {
    private final TicketHtmlService html = new TicketHtmlService(new ObjectMapper(), new TicketQrCodeGenerator(),
            "Test Agent", "help@example.com", "123");
    private final TicketPdfRenderer renderer = new TicketPdfRenderer();

    private static TrainBooking booking(String passengerName) {
        TrainBooking b = new TrainBooking();
        b.setId(11L);
        b.setUserId("owner");
        b.setPnr("1234567890");
        b.setTrainNo("12627");
        b.setTrainName("KARNATAKA EXP");
        b.setFromStn("SBC");
        b.setToStn("NDLS");
        b.setBoardingPoint("SBC");
        b.setJourneyDate(LocalDate.of(2026, 11, 3));
        b.setJClass("3A");
        b.setJQuota("GN");
        b.setIrctcBookingStatus("SUCCESS");
        b.setTicketFare(new BigDecimal("1500.50"));
        b.setPaidAmount(new BigDecimal("1570.00"));
        b.setBookingResponse("{\"psgnDtlList\":[{\"passengerName\":\"" + passengerName
                + "\",\"passengerAge\":30,\"passengerGender\":\"M\",\"bookingStatus\":\"CNF\",\"currentStatus\":\"CNF\"}],"
                + "\"gstCharge\":{\"invoiceNumber\":\"INV1\",\"taxableAmt\":\"100\",\"gstinSuplier\":\"07AAAGI\"}}");
        return b;
    }

    @Test
    void passengerNameMarkupIsEscaped() {
        String out = html.generateTicketHtml(html.normalizeTrainBooking(booking("<script>alert(1)</script>")));

        assertThat(out).doesNotContain("<script>").contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(out).contains("1234567890").contains("INV1").contains("07AAAGI");
    }

    @Test
    void pageReferencesNoRemoteResource() {
        String out = html.generateTicketHtml(html.normalizeTrainBooking(booking("Asha")));

        assertThat(out).doesNotContain("src=\"http").doesNotContain("<link").doesNotContain("@import")
                .doesNotContain("url(http");
    }

    @Test
    void rendererProducesAPdf() {
        byte[] pdf = renderer.convertHtmlToPdf(html.generateTicketHtml(html.normalizeTrainBooking(booking("Asha & <b>Co</b>"))));

        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    }

    @Test
    void onlyTheOwnerOfATicketedBookingGetsThePdf() {
        TrainBookingRepository repo = mock(TrainBookingRepository.class);
        TrainBooking b = booking("Asha");
        when(repo.findById(11L)).thenReturn(Optional.of(b));
        TicketService service = new TicketService(repo, html, renderer);

        assertThat(service.renderPdf(new TicketServiceUseCase.PdfInput("owner", 11L)).bytes()).isNotEmpty();
        assertThatThrownBy(() -> service.renderPdf(new TicketServiceUseCase.PdfInput("intruder", 11L)))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        b.setIrctcBookingStatus("PENDING");
        assertThatThrownBy(() -> service.renderPdf(new TicketServiceUseCase.PdfInput("owner", 11L)))
                .isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));

        b.setIrctcBookingStatus("SUCCESS");
        b.setPnr(null);
        assertThatThrownBy(() -> service.renderPdf(new TicketServiceUseCase.PdfInput("owner", 11L)))
                .isInstanceOf(TrainException.class);
    }

    @Test
    void anAdminGetsThePdfOfAnyTicketedBookingAndUnknownIdsAre404() {
        TrainBookingRepository repo = mock(TrainBookingRepository.class);
        TrainBooking b = booking("Asha");
        when(repo.findById(11L)).thenReturn(Optional.of(b));
        when(repo.findById(99L)).thenReturn(Optional.empty());
        TicketService service = new TicketService(repo, html, renderer);

        TicketServiceUseCase.PdfOutput out = service.renderPdfForAdmin(11L);
        assertThat(out.pnr()).isEqualTo("1234567890");
        assertThat(new String(out.bytes(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
        assertThatThrownBy(() -> service.renderPdfForAdmin(99L)).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        b.setIrctcBookingStatus("PENDING");
        assertThatThrownBy(() -> service.renderPdfForAdmin(11L)).isInstanceOf(TrainException.class)
                .satisfies(t -> assertThat(((TrainException) t).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
    }
}
