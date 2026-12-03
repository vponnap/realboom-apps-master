package com.rider.customerservice.invoice;

import java.util.Set;

/** Fixed values of the customer invoice feature. */
public final class InvoiceConstants {

    private InvoiceConstants() {
    }

    /**
     * Ported business rule: only a ride that has actually finished gets an invoice. The
     * monolith checked for a single COMPLETED status; Rider_RideService's finer-grained
     * post-completion states (payment settling, then closed) all still represent a finished
     * trip, so all four are accepted here rather than just RIDE_COMPLETED.
     */
    public static final Set<String> INVOICEABLE_STATUSES =
            Set.of("RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "CLOSED");

    /** Month part of the invoice number ("RC-" + yyyyMM + "-" + last 6 chars of the ride id). */
    public static final String INVOICE_MONTH_PATTERN = "yyyyMM";
    public static final String INVOICE_NUMBER_PREFIX = "RC-";
    public static final String INVOICE_NUMBER_SEPARATOR = "-";
    /** Month part used when the ride's creation time is missing or unparseable. */
    public static final String UNKNOWN_MONTH_PART = "000000";
    /** How many trailing characters of the ride id end the invoice number. */
    public static final int RIDE_ID_SUFFIX_LENGTH = 6;

    /** Phone masking: every character but the last few is replaced with the mask character. */
    public static final int PHONE_VISIBLE_DIGITS = 4;
    public static final String PHONE_MASK_CHAR = "X";

    /** Fallback display values when the ride or profile does not carry one. */
    public static final String DEFAULT_CUSTOMER_NAME = "Valued Customer";
    public static final String DEFAULT_DRIVER_NAME = "Your Driver";
    public static final String DEFAULT_PAYMENT_METHOD = "Cash";
    public static final String DEFAULT_PAYMENT_STATUS = "CASH_COLLECTED";
}
