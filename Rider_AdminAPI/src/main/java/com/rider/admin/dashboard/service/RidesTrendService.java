package com.rider.admin.dashboard.service;


import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyDefaults;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.integration.ride.RideTrendPoint;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The dashboard's rides-per-day trend. RideService owns the rides and their stored daily numbers; this only asks for them, so no
 * ride data is read or kept here. When RideService answers with no rows at all (a fresh system, no rides yet) the answer is one row
 * of zeros per day, so the chart draws an empty week instead of an error. An outage of RideService is not an empty answer: it is
 * raised to the caller as the 502 or 503 it is.
 */
@Service
public class RidesTrendService {

    /** The most days RideService keeps numbers for. */
    static final int MAX_DAYS = 90;
    /** The span shown when the caller does not choose one. */
    static final int DEFAULT_DAYS = 30;

    private final RideServiceClient rides;
    private final Clock legacyClock;

    /**
     * @param rides       client of RideService's internal admin API
     * @param legacyClock the business-zone clock: "today" is its date, not the server's or UTC's
     */
    public RidesTrendService(RideServiceClient rides, Clock legacyClock) {
        this.rides = rides;
        this.legacyClock = legacyClock;
    }

    /**
     * @param days how many days, today included; clamped to 1..90, 30 when null
     * @return one row per day, oldest first
     */
    public List<RideTrendPoint> trend(Integer days) {
        int span = days == null ? DEFAULT_DAYS : Math.min(Math.max(days, 1), MAX_DAYS);
        List<RideTrendPoint> points = rides.trend(span);
        return points == null || points.isEmpty() ? zeroRows(span) : points;
    }

    private List<RideTrendPoint> zeroRows(int span) {
        LocalDate today = LocalDate.now(legacyClock);
        List<RideTrendPoint> rows = new ArrayList<>(span);
        for (int back = span - 1; back >= 0; back--) {
            rows.add(new RideTrendPoint(today.minusDays(back).toString(), 0, 0, 0, Money.of(BigDecimal.ZERO, MoneyDefaults.currency())));
        }
        return rows;
    }
}
