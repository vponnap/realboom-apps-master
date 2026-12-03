package com.railcab.train.admin.dashboard.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;
import java.util.List;

/** Booking trend for the dashboard chart. */
public record TrainDashboardChartResponse(List<BookingTrendPoint> bookingTrend) {

    /**
     * @param day      weekday name (7 days) or day/month label
     * @param bookings bookings created that day
     * @param revenue  total amount of those bookings, rupees
     */
    public record BookingTrendPoint(String day, long bookings, Money revenue) {
    }
}
