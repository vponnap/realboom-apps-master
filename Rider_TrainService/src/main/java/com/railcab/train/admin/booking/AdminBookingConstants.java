package com.railcab.train.admin.booking;

import java.util.List;

/** Status groups, paging limits and export layout of the admin booking screens. */
public final class AdminBookingConstants {

    /** IRCTC statuses shown as "Confirmed". */
    public static final List<String> CONFIRMED_STATUSES = List.of("CNF", "CONFIRMED", "BOOKED", "SUCCESS");
    /** IRCTC statuses shown as "Cancelled". */
    public static final List<String> CANCELLED_STATUSES = List.of("CANCELLED", "PARTIALLY_CANCELLED");
    /** IRCTC statuses shown as "Failed". */
    public static final List<String> FAILED_STATUSES = List.of("FAILED", "ERROR");
    /** Every status that has its own tab; anything else is "Pending". */
    public static final List<String> ALL_KNOWN_STATUSES = List.of("CNF", "CONFIRMED", "BOOKED", "SUCCESS",
            "CANCELLED", "PARTIALLY_CANCELLED", "FAILED", "ERROR");

    /** Default list page size. */
    public static final int DEFAULT_PAGE_SIZE = 10;
    /** Hard cap on exported rows. */
    public static final int EXPORT_ROW_CAP = 50_000;

    /** Payment status filter values (display labels, as returned in {@code paymentStatus}). */
    public static final String PAYMENT_PAID = "Paid";
    public static final String PAYMENT_FAILED = "Failed";
    public static final String PAYMENT_REFUNDED = "Refunded";
    public static final String PAYMENT_PENDING = "Pending";
    /** Stored local payment statuses that have their own label; anything else is shown as "Pending". */
    public static final List<String> KNOWN_PAYMENT_STATUSES = List.of("PAID", "FAILED", "REFUNDED");
    /** Tab value that means "no restriction". */
    public static final String FILTER_ALL = "All";

    /** Display status labels. */
    public static final String LABEL_CONFIRMED = "Confirmed";
    public static final String LABEL_CANCELLED = "Cancelled";
    public static final String LABEL_FAILED = "Failed";
    public static final String LABEL_PENDING = "Pending";

    /** CSV column titles of the booking export, in order. */
    public static final List<String> EXPORT_HEADERS = List.of("Booking ID", "PNR", "User Name", "User Phone",
            "Train No", "Train Name", "Journey Date", "From", "To", "Class", "Quota", "Passengers", "Ticket Fare",
            "Catering Charge", "Travel Insurance Premium (Incl. of GST)", "IRCTC Convenience Fee (Incl. of GST)",
            "Agent Service Charge", "Payment Gateway Charges (Incl. of GST)", "Payment Fee %", "Net Payable Amount",
            "IRCTC Amount", "Payment Status", "Booking Status", "Booked On", "IRCTC Login");

    private AdminBookingConstants() {
    }
}
