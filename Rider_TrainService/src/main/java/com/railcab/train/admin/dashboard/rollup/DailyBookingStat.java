package com.railcab.train.admin.dashboard.rollup;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The bookings created on one calendar day and what they were worth.
 *
 * @param day      the day, in the service's configured zone
 * @param bookings how many bookings were created that day
 * @param revenue  the total amount of those bookings, rupees
 */
public record DailyBookingStat(LocalDate day, long bookings, BigDecimal revenue) {
}
