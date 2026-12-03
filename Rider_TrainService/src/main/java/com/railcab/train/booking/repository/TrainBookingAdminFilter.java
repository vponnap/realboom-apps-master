package com.railcab.train.booking.repository;

import java.time.LocalDate;
import java.util.List;

/**
 * Filter for the admin booking list and export. Every component is optional: {@code null} or an empty
 * list means "no restriction".
 *
 * @param includeStatuses IRCTC booking statuses to include (case-insensitive); empty = all
 * @param excludeStatuses IRCTC booking statuses to exclude (case-insensitive); empty = none
 * @param journeyFrom     earliest journey date, inclusive
 * @param journeyTo       latest journey date, inclusive
 * @param search          case-insensitive text matched against PNR, client txn id, internal id, train
 *                        number, user id, IRCTC login, contact mobile and contact email
 * @param travelClass     journey class code (for example {@code 3A}), case-insensitive; blank = all
 * @param includePaymentStatuses local payment statuses to include (case-insensitive); empty = all
 * @param excludePaymentStatuses local payment statuses to exclude (case-insensitive); empty = none
 */
public record TrainBookingAdminFilter(
        List<String> includeStatuses,
        List<String> excludeStatuses,
        LocalDate journeyFrom,
        LocalDate journeyTo,
        String search,
        String travelClass,
        List<String> includePaymentStatuses,
        List<String> excludePaymentStatuses) {

    /** Filter without the class and payment-status restrictions. */
    public TrainBookingAdminFilter(List<String> includeStatuses, List<String> excludeStatuses, LocalDate journeyFrom,
                                   LocalDate journeyTo, String search) {
        this(includeStatuses, excludeStatuses, journeyFrom, journeyTo, search, null, null, null);
    }

    /** A filter that matches every booking. */
    public static TrainBookingAdminFilter none() {
        return new TrainBookingAdminFilter(null, null, null, null, null);
    }
}
