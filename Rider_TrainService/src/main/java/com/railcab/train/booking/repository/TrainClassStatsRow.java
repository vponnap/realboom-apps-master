package com.railcab.train.booking.repository;

import java.math.BigDecimal;

/**
 * Per-journey-class aggregate used by the TDR report breakdown and the class-distribution report.
 *
 * @param jClass IRCTC class code
 * @param count  number of bookings
 * @param amount sum of booking totals
 */
public record TrainClassStatsRow(String jClass, long count, BigDecimal amount) {
}
