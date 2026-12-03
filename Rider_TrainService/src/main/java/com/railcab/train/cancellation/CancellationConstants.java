package com.railcab.train.cancellation;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;
import java.util.regex.Pattern;

/** Constants of the cancellation / TDR / Vikalp features. */
public final class CancellationConstants {

    private CancellationConstants() {
    }

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    /** Timeout of every IRCTC servicing call (cancel, TDR, Vikalp, boarding point, refund details). */
    public static final Duration IRCTC_TIMEOUT = Duration.ofSeconds(30);
    /** Timeout of the best-effort PNR refresh after a cancellation. */
    public static final Duration PNR_TIMEOUT = Duration.ofSeconds(5);

    /** IRCTC's published flat minimum cancellation charge per class (before GST), in rupees. */
    public static final Map<String, BigDecimal> FLAT_CHARGE_BY_CLASS = Map.ofEntries(
            Map.entry("1A", new BigDecimal("240")), Map.entry("EC", new BigDecimal("240")),
            Map.entry("EA", new BigDecimal("240")), Map.entry("EV", new BigDecimal("240")),
            Map.entry("2A", new BigDecimal("200")), Map.entry("3A", new BigDecimal("180")),
            Map.entry("CC", new BigDecimal("180")), Map.entry("SL", new BigDecimal("120")),
            Map.entry("2S", new BigDecimal("60")));
    /** Flat charge for classes missing from {@link #FLAT_CHARGE_BY_CLASS}. */
    public static final BigDecimal DEFAULT_FLAT_CHARGE = new BigDecimal("180");
    /** Flat charge for a waitlisted ticket (Rule 2(a)), before GST. */
    public static final BigDecimal WAITLISTED_CHARGE = new BigDecimal("20");
    /** GST on the cancellation charge. */
    public static final BigDecimal GST_RATE = new BigDecimal("0.05");
    public static final BigDecimal QUARTER = new BigDecimal("0.25");
    public static final BigDecimal HALF = new BigDecimal("0.5");
    public static final BigDecimal HUNDRED = new BigDecimal("100");

    public static final Duration BAND_48_HOURS = Duration.ofHours(48);
    public static final Duration BAND_12_HOURS = Duration.ofHours(12);
    public static final Duration BAND_4_HOURS = Duration.ofHours(4);

    public static final String TATKAL_QUOTA = "TQ";

    // ---- price breakdown labels (shown to the customer) ----
    public static final String LABEL_TICKET_FARE = "Ticket Fare";
    public static final String LABEL_CANCELLATION_CHARGE = "IRCTC Cancellation Charge";
    public static final String LABEL_CONVENIENCE_FEE = "IRCTC Convenience Fee (Incl. of GST)";
    public static final String LABEL_AGENT_CHARGE = "Agent Service Charge";
    public static final String LABEL_PG_CHARGES = "Payment Gateway Charges (Incl. of GST)";
    public static final String LABEL_ESTIMATED_REFUND = "Estimated Refund";

    // ---- cancellation row states (train_cancellations.tdr_status) ----
    /** Cancelled; no TDR filed yet. */
    public static final String STATUS_PENDING = "PENDING";
    /** Cancel request sent but IRCTC's answer is unknown; reconciliation settles it. */
    public static final String STATUS_PENDING_VERIFICATION = "PENDING_VERIFICATION";
    /** IRCTC definitely refused the cancel request. */
    public static final String STATUS_CANCEL_REJECTED = "CANCEL_REJECTED";
    /** TDR request sent but IRCTC's answer is unknown. */
    public static final String STATUS_TDR_PENDING_VERIFICATION = "TDR_PENDING_VERIFICATION";
    public static final String STATUS_FILED = "FILED";
    public static final String STATUS_REJECTED = "REJECTED";
    /** Could not be settled automatically; flagged for operations. */
    public static final String STATUS_MANUAL_REVIEW = "MANUAL_REVIEW";

    // ---- booking IRCTC statuses ----
    public static final String BOOKING_CANCELLED = "CANCELLED";
    public static final String BOOKING_PARTIALLY_CANCELLED = "PARTIALLY_CANCELLED";
    public static final String BOOKING_VIKALP_OPTED = "VIKALP_OPTED";

    /** Prefix of an agent cancellation transaction id. */
    public static final String CANCEL_ID_PREFIX = "CAN";
    /** Prefix of the synthetic id under which a TDR request is recorded in train_cancellations. */
    public static final String TDR_ID_PREFIX = "TDR";
    /** Hex characters of the digest kept in a derived id. */
    public static final int DERIVED_ID_HEX_LENGTH = 14;

    /** Optimistic-lock retries after the first attempt. */
    public static final int MAX_OPTIMISTIC_RETRIES = 2;

    /** Passenger token: one Y/N per passenger position, six positions. */
    public static final Pattern PSGN_TOKEN_PATTERN = Pattern.compile("^[YN]{6}$");
    public static final Pattern PNR_PATTERN = Pattern.compile("^\\d{10}$");
    public static final Pattern DIGITS_PATTERN = Pattern.compile("^\\d+$");

    /** How long to wait before concluding that IRCTC never processed a cancel it has no record of. */
    public static final Duration UNKNOWN_CANCEL_GRACE = Duration.ofMinutes(30);
    /** After this long without an answer a pending verification is escalated to operations. */
    public static final Duration UNKNOWN_ESCALATE_AFTER = Duration.ofHours(24);

    public static final String MSG_PENDING_CANCEL =
            "We are confirming your cancellation with IRCTC. Please check the booking status shortly; "
                    + "do not cancel again.";
    public static final String MSG_PENDING_TDR =
            "We are confirming your TDR request with IRCTC. Please check back shortly; do not file again.";
    public static final String MSG_PENDING_BOARDING =
            "We are confirming the boarding point change with IRCTC. Please check your ticket shortly.";
    public static final String MSG_PENDING_VIKALP =
            "We are confirming your Vikalp choice with IRCTC. Please check your booking shortly.";

    /** Actor recorded on cancellation changes made by the background settler. */
    public static final String SYSTEM_ACTOR = "system";
}
