package com.railcab.train.ticket;

import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.TrainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Locale;

/** Loads the caller's booking and renders its ERS. No transaction is held while the PDF is rendered. */
@Service
public class TicketService implements TicketServiceUseCase {

    private final TrainBookingRepository bookings;
    private final TicketHtmlService htmlService;
    private final TicketPdfRenderer pdfRenderer;

    /**
     * Creates the service.
     *
     * @param bookings    booking port
     * @param htmlService ERS HTML builder
     * @param pdfRenderer HTML to PDF
     */
    public TicketService(TrainBookingRepository bookings, TicketHtmlService htmlService, TicketPdfRenderer pdfRenderer) {
        this.bookings = bookings;
        this.htmlService = htmlService;
        this.pdfRenderer = pdfRenderer;
    }

    @Override
    public PdfOutput renderPdf(PdfInput input) {
        TrainBooking booking = bookings.findById(input.bookingId())
                .filter(b -> input.userId() != null && input.userId().equals(b.getUserId()))
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        return render(booking);
    }

    @Override
    public PdfOutput renderPdfForAdmin(Long bookingId) {
        TrainBooking booking = bookings.findById(bookingId)
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        return render(booking);
    }

    private PdfOutput render(TrainBooking booking) {
        String status = booking.getIrctcBookingStatus() == null ? "" : booking.getIrctcBookingStatus().toUpperCase(Locale.ROOT);
        boolean hasPnr = booking.getPnr() != null && !booking.getPnr().isBlank();
        if (!hasPnr || !TicketConstants.TICKETED_STATUSES.contains(status)) {
            throw new TrainException("ERS not available - no confirmed ticket with a PNR for this booking",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        TicketData ticket = htmlService.normalizeTrainBooking(booking);
        byte[] pdf = pdfRenderer.convertHtmlToPdf(htmlService.generateTicketHtml(ticket));
        return new PdfOutput(pdf, booking.getPnr());
    }
}
