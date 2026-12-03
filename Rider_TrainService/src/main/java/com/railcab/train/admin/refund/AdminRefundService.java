package com.railcab.train.admin.refund;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.admin.OwnerLookup;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.AdminBookingMapper;
import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.admin.refund.dto.BookingSyncResult;
import com.railcab.train.admin.refund.dto.CancellationRefundActionResult;
import com.railcab.train.admin.refund.dto.RefundActionResult;
import com.railcab.train.admin.refund.dto.RefundsSyncResponse;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcBookingStatusLookup;
import com.railcab.train.irctc.IrctcBookingStatusLookup.IrctcBookingStatus;
import com.railcab.train.refund.RefundConstants;
import com.railcab.train.refund.RefundEligibility;
import com.railcab.train.refund.RefundSyncUseCase;
import com.railcab.train.refund.TrainRefundUseCase;
import com.railcab.train.refund.TrainRefundUseCase.RefundOutcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Admin refund screens and actions. The money movement itself lives in the refund engine
 * ({@link TrainRefundUseCase}); this class lists, maps outcomes to HTTP errors and re-checks IRCTC.
 */
@Service
public class AdminRefundService implements AdminRefundUseCase {

    private static final Logger log = LoggerFactory.getLogger(AdminRefundService.class);

    private final TrainBookingRepository bookings;
    private final TrainCancellationRepository cancellations;
    private final TrainRefundUseCase refunds;
    private final RefundSyncUseCase refundSync;
    private final IrctcBookingStatusLookup irctcLookup;
    private final AdminBookingMapper mapper;
    private final UserDirectory users;
    private final TransactionOperations tx;

    /**
     * @param bookings      booking port
     * @param cancellations cancellation port
     * @param refunds       refund engine
     * @param refundSync    refund settle operations
     * @param irctcLookup   asks IRCTC what happened to a booking
     * @param mapper        DTO mapper
     * @param users         user directory
     * @param tx            transaction runner for the short database write of a sync
     */
    public AdminRefundService(TrainBookingRepository bookings, TrainCancellationRepository cancellations,
                              TrainRefundUseCase refunds, RefundSyncUseCase refundSync,
                              IrctcBookingStatusLookup irctcLookup, AdminBookingMapper mapper, UserDirectory users,
                              TransactionOperations tx) {
        this.bookings = bookings;
        this.cancellations = cancellations;
        this.refunds = refunds;
        this.refundSync = refundSync;
        this.irctcLookup = irctcLookup;
        this.mapper = mapper;
        this.users = users;
        this.tx = tx;
    }

    @Override
    public List<TrainBookingItem> list(String refundStatus, boolean flagged) {
        List<TrainBooking> rows;
        if (flagged) {
            rows = bookings.findFlaggedForRefund(AdminRefundConstants.LIST_LIMIT);
        } else if (refundStatus != null && !refundStatus.isBlank()) {
            rows = bookings.findByRefundStatus(refundStatus.trim(), AdminRefundConstants.LIST_LIMIT);
        } else {
            rows = bookings.findRefundEligible(AdminRefundConstants.LIST_LIMIT);
        }
        return items(rows);
    }

    @Override
    public List<TrainBookingItem> stuck() {
        return items(bookings.findStuckRefunds(AdminRefundConstants.LIST_LIMIT));
    }

    @Override
    public RefundsSyncResponse syncAll(String actor) {
        return new RefundsSyncResponse(refundSync.syncAllProcessing(actor));
    }

    @Override
    public RefundActionResult refundNoTicket(Long bookingId, String actor) {
        RefundOutcome outcome = refunds.refundUnticketedBooking(bookingId, actor, false);
        requireAccepted(outcome);
        return new RefundActionResult(bookingId, outcome.refundId(), Amounts.of(outcome.amount()), outcome.status().name(),
                outcome.message());
    }

    @Override
    public CancellationRefundActionResult refundCancellation(Long bookingId, String actor) {
        bookings.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));
        // The refund covers the sum of all cancellations of the booking, so any cancellation with a
        // refund amount identifies the request; the newest one is used.
        TrainCancellation cancellation = cancellations.findByBookingId(bookingId).stream()
                .filter(c -> c.getRefundAmount() != null && c.getRefundAmount().signum() > 0)
                .max(Comparator.comparing(TrainCancellation::getId))
                .orElseThrow(() -> TrainException.conflict("No cancellation with a refund amount exists for this booking"));
        RefundOutcome outcome = refunds.refundCancellation(cancellation.getId(), actor);
        requireAccepted(outcome);
        BigDecimal total = bookings.findById(bookingId).map(TrainBooking::getRefundedAmount).orElse(outcome.amount());
        return new CancellationRefundActionResult(bookingId, outcome.refundId(), Amounts.of(outcome.amount()), Amounts.of(total),
                outcome.status().name(), outcome.message());
    }

    @Override
    public BookingSyncResult sync(Long bookingId, String actor) {
        TrainBooking existing = bookings.findById(bookingId).orElseThrow(() -> TrainException.notFound("Booking not found"));

        // The IRCTC call happens outside any transaction.
        IrctcBookingStatus status = irctcLookup.lookup(existing.getClientTxnId());
        StringBuilder message = new StringBuilder(applyIrctcOutcome(bookingId, status, actor));

        if (RefundConstants.STATUS_PROCESSING.equals(RefundEligibility.refundStatus(
                bookings.findById(bookingId).orElse(existing)))) {
            RefundOutcome refund = refundSync.syncProcessingRefund(bookingId, actor);
            message.append(" Refund: ").append(refund.status()).append(" - ").append(refund.message()).append('.');
        }

        TrainBooking current = bookings.findById(bookingId).orElse(existing);
        TrainBookingItem item = mapper.toItem(current, users.find(current.getUserId()).orElse(null));
        return new BookingSyncResult(item, message.toString());
    }

    /**
     * Records IRCTC's verdict where it is safe to do so. Only a confirmed FAILED on a still-PENDING booking
     * is applied (and flagged for refund); a ticket reported by IRCTC is left to the reconciliation job,
     * which owns the full confirmation flow.
     */
    private String applyIrctcOutcome(Long bookingId, IrctcBookingStatus status, String actor) {
        try {
            return tx.execute(s -> recordIrctcOutcome(bookingId, status, actor));
        } catch (OptimisticLockingFailureException e) {
            log.warn("train.admin.sync.conflict booking={}", bookingId);
            throw TrainException.conflict("The booking was changed by another process; retry");
        }
    }

    private String recordIrctcOutcome(Long bookingId, IrctcBookingStatus status, String actor) {
        TrainBooking booking = bookings.findById(bookingId)
                .orElseThrow(() -> TrainException.notFound("Booking not found"));
        switch (status.outcome()) {
            case FAILED:
                if (!"PENDING".equals(RefundEligibility.upper(booking.getIrctcBookingStatus()))) {
                    return "IRCTC reports the booking as failed; the booking is already "
                            + booking.getIrctcBookingStatus() + ".";
                }
                booking.setIrctcBookingStatus(RefundConstants.IRCTC_FAILED);
                boolean paid = RefundConstants.PAYMENT_PAID.equals(RefundEligibility.upper(booking.getLocalPaymentStatus()));
                if (paid && booking.getRefundFlaggedAt() == null) {
                    booking.setRefundFlaggedAt(OffsetDateTime.now());
                }
                booking.setUpdatedBy(actor);
                bookings.saveAndFlush(booking);
                return paid ? "IRCTC confirms the booking failed; it can now be refunded."
                        : "IRCTC confirms the booking failed.";
            case SUCCESS:
                return "IRCTC reports a ticket was issued for this booking; the reconciliation job completes the confirmation.";
            case PENDING:
                return "IRCTC is still processing this booking.";
            default:
                return "IRCTC could not be reached; try again later.";
        }
    }

    private void requireAccepted(RefundOutcome outcome) {
        switch (outcome.status()) {
            case NOT_ELIGIBLE -> throw TrainException.conflict(outcome.message());
            case FAILED -> throw new TrainException(outcome.message(), HttpStatus.BAD_GATEWAY);
            default -> {
                // REFUNDED, PROCESSING and ALREADY_REFUNDED are reported to the admin as they are
            }
        }
    }

    private List<TrainBookingItem> items(List<TrainBooking> rows) {
        List<String> ids = rows.stream().map(TrainBooking::getUserId).filter(Objects::nonNull).distinct().toList();
        Map<String, UserSummary> owners = ids.isEmpty() ? Map.of() : users.findAll(ids);
        return rows.stream().map(b -> mapper.toItem(b, OwnerLookup.of(owners, b.getUserId()))).toList();
    }
}
