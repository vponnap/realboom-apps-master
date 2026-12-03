package com.railcab.train.admin.booking;

import com.railcab.train.admin.booking.dto.AdminCancelBookingRequest;
import com.railcab.train.admin.booking.dto.AdminCancellationChargesRequest;
import com.railcab.train.admin.booking.dto.AdminFileTdrRequest;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.ticket.TicketServiceUseCase.PdfOutput;

/**
 * Admin actions on any customer's booking: cancel, fee preview, TDR filing and ticket download. These reuse
 * the customer flows without the owner check; the gateway privilege is the authorisation and the acting
 * admin (from the token) plus the reason are recorded.
 */
public interface AdminBookingActionUseCase {

    /**
     * Previews the cancellation charges of a live booking.
     *
     * @param bookingId the booking
     * @param request   the passenger selection
     * @return the charges (always confirmed)
     */
    LifecycleOutput cancellationCharges(Long bookingId, AdminCancellationChargesRequest request);

    /**
     * Cancels passengers on the customer's behalf. Idempotent: repeating the same request never cancels
     * twice; {@code confirmed == false} means IRCTC has not answered yet and reconciliation will settle it.
     *
     * @param bookingId the booking
     * @param adminId   the acting admin (token subject)
     * @param request   passenger selection and reason
     * @return the outcome
     */
    LifecycleOutput cancel(Long bookingId, String adminId, AdminCancelBookingRequest request);

    /**
     * Files a TDR on the customer's behalf (idempotent like the customer flow).
     *
     * @param bookingId the booking
     * @param adminId   the acting admin (token subject)
     * @param request   TDR fields and reason
     * @return the outcome
     */
    LifecycleOutput fileTdr(Long bookingId, String adminId, AdminFileTdrRequest request);

    /**
     * Renders the ticket PDF of any ticketed booking.
     *
     * @param bookingId the booking
     * @return the PDF bytes and PNR
     */
    PdfOutput ticketPdf(Long bookingId);
}
