package com.railcab.reports.htmltemplate.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in sample data for previews sent without sample data: a small ride report with names in Latin, Hindi, Telugu,
 * Tamil, Kannada, Malayalam and Arabic script, so an author sees immediately whether the template's fonts cover them.
 * The names are invented.
 */
public final class HtmlTemplateSamples {

    private static final String KEY_BOOKING = "bookingId";
    private static final String KEY_CUSTOMER = "customerName";
    private static final String KEY_CITY = "city";
    private static final String KEY_AMOUNT = "amount";
    private static final String KEY_STATUS = "status";

    /** The built-in sample. */
    public static final HtmlSampleData BUILT_IN = new HtmlSampleData(
            "Daily ride summary (sample)",
            "DAILY",
            "24-10-2026",
            "24-10-2026",
            List.of(new HtmlSampleData.Column(KEY_BOOKING, "Booking"),
                    new HtmlSampleData.Column(KEY_CUSTOMER, "Customer"),
                    new HtmlSampleData.Column(KEY_CITY, "City"),
                    new HtmlSampleData.Column(KEY_AMOUNT, "Amount"),
                    new HtmlSampleData.Column(KEY_STATUS, "Status")),
            List.of(row("BK-1001", "Asha Rao", "Bengaluru", "245.50", "COMPLETED"),
                    row("BK-1002", "राहुल शर्मा", "दिल्ली", "310.00", "COMPLETED"),
                    row("BK-1003", "శ్రీనివాస్ రెడ్డి", "హైదరాబాద్", "180.75", "CANCELLED"),
                    row("BK-1004", "கார்த்திக்", "சென்னை", "420.00", "COMPLETED"),
                    row("BK-1005", "ಮಂಜುನಾಥ್", "ಮೈಸೂರು", "150.25", "COMPLETED"),
                    row("BK-1006", "അനിൽ കുമാർ", "കൊച്ചി", "275.00", "COMPLETED"),
                    row("BK-1007", "سارة أحمد", "دبي", "390.40", "COMPLETED"),
                    row("BK-1008", "Imran Khan", "Pune", "99.99", "REFUNDED")),
            List.of(new HtmlSampleData.Parameter("status", "IN", "COMPLETED, CANCELLED, REFUNDED")),
            List.of(new HtmlSampleData.CustomFieldSample("driverRating", "Driver rating", "DECIMAL")),
            KEY_AMOUNT);

    private HtmlTemplateSamples() {
    }

    private static Map<String, Object> row(String booking, String customer, String city, String amount,
            String status) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(KEY_BOOKING, booking);
        row.put(KEY_CUSTOMER, customer);
        row.put(KEY_CITY, city);
        row.put(KEY_AMOUNT, amount);
        row.put(KEY_STATUS, status);
        row.put("driverRating", "4.8");
        return row;
    }
}
