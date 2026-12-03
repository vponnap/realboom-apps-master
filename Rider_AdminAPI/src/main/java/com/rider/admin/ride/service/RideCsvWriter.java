package com.rider.admin.ride.service;


import com.rider.admin.shared.money.Money;
import com.rider.admin.ride.dto.BookingRideView;

import java.util.List;

/**
 * Renders rides as CSV (RFC 4180 quoting). Cells that start with a formula character are prefixed with an
 * apostrophe so a spreadsheet does not run them (user-typed text such as addresses ends up in this file).
 */
final class RideCsvWriter {

    private RideCsvWriter() {
    }

    static String write(List<BookingRideView> rides) {
        StringBuilder out = new StringBuilder(String.join(",", RideExportConstants.CSV_HEADER)).append(RideExportConstants.CSV_LINE_END);
        for (BookingRideView r : rides) {
            out.append(String.join(",",
                    cell(r.getRideId()), cell(r.getStatus()), cell(r.getCreatedAt()), cell(r.getUserId()),
                    cell(r.getDriverId()), cell(r.getVehicleType()), cell(r.getPickupLocation()),
                    cell(r.getDropLocation()), cell(Money.valueOf(r.getTotalAmount())), cell(Money.valueOf(r.getCancellationFee())),
                    cell(r.getCancellationReason()))).append(RideExportConstants.CSV_LINE_END);
        }
        return out.toString();
    }

    static String cell(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0 && !(value instanceof Number)) {
            text = "'" + text;
        }
        if (text.indexOf(',') >= 0 || text.indexOf('"') >= 0 || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }
}
