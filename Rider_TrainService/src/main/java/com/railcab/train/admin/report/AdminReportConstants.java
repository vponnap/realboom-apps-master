package com.railcab.train.admin.report;

import java.util.List;
import java.util.Map;

/** Labels and CSV layouts of the train admin reports. */
public final class AdminReportConstants {

    /** Display names of IRCTC class codes. */
    public static final Map<String, String> TRAIN_CLASS_LABELS = Map.ofEntries(
            Map.entry("1A", "AC First Class"), Map.entry("2A", "AC 2 Tier"), Map.entry("3A", "AC 3 Tier"),
            Map.entry("SL", "Sleeper Class"), Map.entry("CC", "AC Chair Car"), Map.entry("EC", "Exec Chair Car"),
            Map.entry("2S", "Second Sitting"), Map.entry("FC", "First Class"));

    /** CSV titles of the TDR report (one row per class). */
    public static final List<String> TDR_HEADERS = List.of("Travel Class", "Cancelled Bookings", "Refund Value (INR)");
    /** CSV titles of the performance report (one summary row). */
    public static final List<String> PERFORMANCE_HEADERS = List.of("Total Bookings", "Auto-Confirm Rate (%)",
            "Cancellation Rate (%)", "Refund Completion Rate (%)");

    /** Default look-back when no from_date is given. */
    public static final int DEFAULT_RANGE_DAYS = 30;

    /** Statuses counted as confirmed in the performance report. */
    public static final List<String> CONFIRMED_STATUSES = List.of("CNF", "CONFIRMED", "BOOKED", "SUCCESS");
    /** Statuses counted as cancelled in the performance report. */
    public static final List<String> CANCELLED_STATUSES = List.of("CANCELLED", "PARTIALLY_CANCELLED");

    private AdminReportConstants() {
    }
}
