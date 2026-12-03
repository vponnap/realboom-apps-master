package com.railcab.train.ticket;

/** Produces the ERS PDF of a booking for its owner. */
public interface TicketServiceUseCase {

    /**
     * Renders the ticket PDF. Only the booking's owner may read it (404 otherwise, so ids can not be
     * probed), and only for a ticketed booking: a confirmed IRCTC status with a PNR (422 otherwise).
     *
     * @param input caller and booking id
     * @return the PDF
     */
    PdfOutput renderPdf(PdfInput input);

    /**
     * Renders the ticket PDF of any booking for an admin (not owner-scoped). The caller must already be
     * authorised by the gateway privilege; the same ticketed-booking rule applies (422 otherwise).
     *
     * @param bookingId the booking id
     * @return the PDF
     * @throws com.railcab.train.common.TrainException 404 when the booking does not exist
     */
    PdfOutput renderPdfForAdmin(Long bookingId);

    /** Input of {@link #renderPdf}. @param userId the caller @param bookingId the booking id */
    record PdfInput(String userId, Long bookingId) {
    }

    /** Output of {@link #renderPdf}. @param bytes PDF bytes @param pnr the booking's PNR */
    record PdfOutput(byte[] bytes, String pnr) {
    }
}
