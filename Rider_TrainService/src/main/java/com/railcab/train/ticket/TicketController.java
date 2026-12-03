package com.railcab.train.ticket;

import com.railcab.train.common.WebConstants;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Serves the ERS PDF of a booking to its owner. */
@RestController
@RequestMapping("/api/v1/train/bookings")
@Tag(name = "Ticket", description = "Electronic Reservation Slip (ticket) PDF.")
public class TicketController {

    private final TicketServiceUseCase service;

    /**
     * Creates the controller.
     *
     * @param service use case
     */
    public TicketController(TicketServiceUseCase service) {
        this.service = service;
    }

    /** Streams the ERS PDF inline, never cached. */
    @Operation(summary = "Download the ticket PDF",
            description = "Owner only; 404 for anyone else. 422 unless the booking is ticketed (confirmed with a PNR).")
    @GetMapping(value = "/{id}/ticket.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> ticketPdf(@Parameter(description = "Booking id") @PathVariable Long id) {
        String userId = CurrentUser.requireId();
        TicketServiceUseCase.PdfOutput pdf = service.renderPdf(new TicketServiceUseCase.PdfInput(userId, id));
        String safePnr = pdf.pnr().replaceAll("[^A-Za-z0-9]", "");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(WebConstants.ERS_FILE_PREFIX + safePnr + WebConstants.PDF_EXTENSION).build().toString())
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .header(HttpHeaders.PRAGMA, WebConstants.NO_CACHE)
                .header(WebConstants.X_CONTENT_TYPE_OPTIONS, WebConstants.NOSNIFF)
                .contentLength(pdf.bytes().length)
                .body(pdf.bytes());
    }
}
