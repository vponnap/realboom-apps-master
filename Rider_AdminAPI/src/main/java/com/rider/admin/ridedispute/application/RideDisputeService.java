package com.rider.admin.ridedispute.application;

import com.rider.admin.ridedispute.domain.DisputeResolution;
import com.rider.admin.ridedispute.domain.DisputeStatus;
import com.rider.admin.ridedispute.domain.DisputedRide;
import com.rider.admin.ridedispute.domain.DisputedRidePage;
import com.rider.admin.ridedispute.domain.ResolveDisputeCommand;
import com.rider.admin.ridedispute.domain.RideDisputeConstants;
import com.rider.admin.ridedispute.domain.RideDisputeGateway;
import com.rider.admin.shared.exception.riderException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Use cases of the ops dispute queue for early-drop rides: list the queue and settle one ride. RideService owns the
 * ride and the fare; this service only checks the request and forwards it (privileges RIDE_DISPUTE_LIST and
 * RIDE_DISPUTE_UPDATE are enforced at the gateway).
 */
@Service
public class RideDisputeService {

    private final RideDisputeGateway gateway;

    public RideDisputeService(RideDisputeGateway gateway) {
        this.gateway = gateway;
    }

    /**
     * One page of the queue. A missing status means {@link RideDisputeConstants#DEFAULT_STATUS}; a negative page is
     * read as 0 and the size is kept within 1..{@link RideDisputeConstants#MAX_PAGE_SIZE}.
     */
    public DisputedRidePage list(DisputeStatus status, int page, int size) {
        DisputeStatus effective = status == null ? RideDisputeConstants.DEFAULT_STATUS : status;
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? RideDisputeConstants.DEFAULT_PAGE_SIZE : Math.min(size, RideDisputeConstants.MAX_PAGE_SIZE);
        return gateway.findDisputes(effective, safePage, safeSize);
    }

    /**
     * Settles a dispute. The final fare is sent only for ADJUST (required there, never negative); the note is
     * required and trimmed; the actor is the signed-in admin.
     */
    public DisputedRide resolve(String rideId, DisputeResolution resolution, BigDecimal finalFare, String finalFareCurrency,
                                String note, String actorUserId) {
        if (rideId == null || rideId.isBlank()) {
            throw riderException.badRequest(RideDisputeConstants.RIDE_ID_REQUIRED);
        }
        if (resolution == null) {
            throw riderException.badRequest(RideDisputeConstants.RESOLUTION_REQUIRED);
        }
        String trimmedNote = note == null ? "" : note.trim();
        if (trimmedNote.isEmpty()) {
            throw riderException.badRequest(RideDisputeConstants.NOTE_REQUIRED);
        }
        if (trimmedNote.length() > RideDisputeConstants.NOTE_MAX_LENGTH) {
            throw riderException.badRequest(RideDisputeConstants.NOTE_TOO_LONG);
        }
        BigDecimal fare = null;
        if (resolution.requiresFinalFare()) {
            if (finalFare == null) {
                throw riderException.badRequest(RideDisputeConstants.FINAL_FARE_REQUIRED);
            }
            if (finalFare.signum() < 0) {
                throw riderException.badRequest(RideDisputeConstants.FINAL_FARE_NEGATIVE);
            }
            fare = finalFare;
        }
        return gateway.resolve(new ResolveDisputeCommand(rideId.trim(), resolution, fare, fare == null ? null : finalFareCurrency, trimmedNote, actorUserId));
    }
}
