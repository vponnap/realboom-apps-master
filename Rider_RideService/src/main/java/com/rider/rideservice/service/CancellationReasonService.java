package com.rider.rideservice.service;

import com.rider.rideservice.dto.CancellationReasonDto;
import org.springframework.stereotype.Service;

import java.util.List;

/** Static catalog — ported from the monolith's CancellationReasonController's reason list. */
@Service
public class CancellationReasonService {

    private static final List<CancellationReasonDto> REASONS = List.of(
            new CancellationReasonDto("CHANGE_OF_PLANS", "Change of plans", "RIDER"),
            new CancellationReasonDto("WAIT_TOO_LONG", "Driver is taking too long", "RIDER"),
            new CancellationReasonDto("WRONG_PICKUP", "Wrong pickup location", "RIDER"),
            new CancellationReasonDto("FOUND_ANOTHER_RIDE", "Found another ride", "RIDER"),
            new CancellationReasonDto("PRICE_TOO_HIGH", "Fare is too high", "RIDER"),
            new CancellationReasonDto("RIDER_NOT_RESPONDING", "Rider not responding", "DRIVER"),
            new CancellationReasonDto("RIDER_NOT_AT_PICKUP", "Rider not at pickup location", "DRIVER"),
            new CancellationReasonDto("VEHICLE_ISSUE", "Vehicle issue", "DRIVER"),
            new CancellationReasonDto("OTHER", "Other", "BOTH")
    );

    /** Full catalog, in fixed display order. */
    public List<CancellationReasonDto> list() {
        return REASONS;
    }
}
