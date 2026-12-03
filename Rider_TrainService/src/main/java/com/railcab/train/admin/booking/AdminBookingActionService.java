package com.railcab.train.admin.booking;

import com.railcab.train.admin.booking.dto.AdminCancelBookingRequest;
import com.railcab.train.admin.booking.dto.AdminCancellationChargesRequest;
import com.railcab.train.admin.booking.dto.AdminFileTdrRequest;
import com.railcab.train.cancellation.TrainCancellationUseCase;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.ticket.TicketServiceUseCase;
import com.railcab.train.ticket.TicketServiceUseCase.PdfOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Implements {@link AdminBookingActionUseCase} on top of the cancellation and ticket use cases. Every action
 * writes one audit line (admin id, booking id, outcome; the free-text reason is stored on the cancellation
 * record, not logged).
 */
@Service
public class AdminBookingActionService implements AdminBookingActionUseCase {

    private static final Logger log = LoggerFactory.getLogger(AdminBookingActionService.class);

    private final TrainCancellationUseCase cancellations;
    private final TicketServiceUseCase tickets;

    /**
     * @param cancellations the cancellation / TDR use case
     * @param tickets       the ticket use case
     */
    public AdminBookingActionService(TrainCancellationUseCase cancellations, TicketServiceUseCase tickets) {
        this.cancellations = cancellations;
        this.tickets = tickets;
    }

    @Override
    public LifecycleOutput cancellationCharges(Long bookingId, AdminCancellationChargesRequest request) {
        return cancellations.adminCancellationCharges(
                new TrainCancellationUseCase.AdminChargesInput(bookingId, request.psgnToken()));
    }

    @Override
    public LifecycleOutput cancel(Long bookingId, String adminId, AdminCancelBookingRequest request) {
        LifecycleOutput out = cancellations.adminCancel(new TrainCancellationUseCase.AdminCancelInput(
                adminId, bookingId, request.psgnToken(), request.reason().trim()));
        log.info("train.admin.cancel actor={} booking={} confirmed={}", adminId, bookingId, out.confirmed());
        return out;
    }

    @Override
    public LifecycleOutput fileTdr(Long bookingId, String adminId, AdminFileTdrRequest request) {
        FileTdrRequest tdr = new FileTdrRequest(request.psgnToken(), request.rsnIndex(), request.eftFlag(),
                request.eftAmount(), request.eftNumber(), request.eftDate(), request.remarks());
        LifecycleOutput out = cancellations.adminFileTdr(new TrainCancellationUseCase.AdminTdrInput(
                adminId, bookingId, tdr, request.reason().trim()));
        log.info("train.admin.file-tdr actor={} booking={} confirmed={}", adminId, bookingId, out.confirmed());
        return out;
    }

    @Override
    public PdfOutput ticketPdf(Long bookingId) {
        return tickets.renderPdfForAdmin(bookingId);
    }
}
