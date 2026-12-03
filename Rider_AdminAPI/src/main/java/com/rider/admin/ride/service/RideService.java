package com.rider.admin.ride.service;


import com.rider.admin.shared.money.Money;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.ride.source.RideAdminSource;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Admin ride operations; the data lives wherever {@link RideAdminSource} points (Mongo or RideService). */
@Service
@RequiredArgsConstructor
public class RideService {

    private final RideAdminSource source;
    private final AuditService auditService;

    public PageResponse<BookingRideView> findAll(String driverId, String userId, String status,
                                                 String vehicleType, Instant from, Instant to,
                                                 int page, int size) {
        requireValidRange(from, to);
        return source.findAll(driverId, userId, status, vehicleType, from, to, page, size);
    }

    /** Rejects a date range whose start is after its end; either bound may be absent. */
    static void requireValidRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw riderException.badRequest("'from' must not be after 'to'");
        }
    }

    public BookingRideView findById(String id) {
        return source.findById(id);
    }

    public BookingRideView overrideFare(String id, Money newFare, String reason, AuthContext auth) {
        BookingRideView ride = source.overrideFare(id, newFare, reason, auth.getUserId());
        auditService.log(auth.getUserId(), auth.getRole(), "booking_ride.override_fare", "Ride", id, null, null, true, null, null, null);
        return ride;
    }

    public BookingRideView overrideCancellationFee(String id, Money fee, String reason, AuthContext auth) {
        BookingRideView ride = source.overrideCancellationFee(id, fee, reason, auth.getUserId());
        auditService.log(auth.getUserId(), auth.getRole(), "booking_ride.override_cancellation_fee", "Ride", id, null,
                Map.of("fee", fee), true, null, null, null);
        return ride;
    }

    /**
     * CSV of the rides matching the filters, newest first, capped at {@link RideExportConstants#MAX_ROWS}.
     *
     * @return the CSV text, including the header row
     */
    public String exportCsv(String driverId, String userId, String status, String vehicleType, Instant from, Instant to) {
        requireValidRange(from, to);
        List<BookingRideView> rows = new ArrayList<>();
        int page = 0;
        PageResponse<BookingRideView> chunk;
        do {
            chunk = source.findAll(driverId, userId, status, vehicleType, from, to, page++, RideExportConstants.CHUNK_SIZE);
            if (chunk.getContent() != null) {
                rows.addAll(chunk.getContent());
            }
        } while (!chunk.isLast() && chunk.getContent() != null && !chunk.getContent().isEmpty()
                && rows.size() < RideExportConstants.MAX_ROWS);
        List<BookingRideView> capped = rows.size() > RideExportConstants.MAX_ROWS
                ? rows.subList(0, RideExportConstants.MAX_ROWS) : rows;
        return RideCsvWriter.write(capped);
    }

    public BookingRideView forceComplete(String id, String reason, Money overrideFare, AuthContext auth) {
        BookingRideView ride = source.forceComplete(id, reason, overrideFare, auth.getUserId());
        auditService.log(auth.getUserId(), auth.getRole(), "booking_ride.force_complete", "Ride", id, null, null, true, null, null, null);
        return ride;
    }

    public BookingRideView reassign(String id, String newDriverId, String reason, AuthContext auth) {
        BookingRideView ride = source.reassign(id, newDriverId, reason, auth.getUserId());
        auditService.log(auth.getUserId(), auth.getRole(), "booking_ride.reassign", "Ride", id, null,
                Map.of("driverId", newDriverId), true, null, null, null);
        return ride;
    }

    public BookingRideView cancel(String id, String reason, AuthContext auth) {
        BookingRideView ride = source.cancel(id, reason, auth.getUserId());
        auditService.log(auth.getUserId(), auth.getRole(), "booking_ride.cancel", "Ride", id, null, null, true, null, null, null);
        return ride;
    }
}
