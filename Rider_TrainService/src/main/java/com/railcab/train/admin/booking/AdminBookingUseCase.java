package com.railcab.train.admin.booking;

import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.admin.booking.dto.TrainBookingListResponse;

import java.util.List;

/** Admin read access to train bookings: paged list, detail and export. */
public interface AdminBookingUseCase {

    /**
     * Server-side paged list, newest first, with unfiltered tab counts.
     *
     * @param input paging (one-based) and filters
     * @return one page of bookings
     */
    TrainBookingListResponse list(ListInput input);

    /**
     * Rows for a CSV export, newest first, capped at {@link AdminBookingConstants#EXPORT_ROW_CAP}.
     *
     * @param input filters
     * @return headers and rows
     */
    ExportOutput export(ExportInput input);

    /**
     * @param id booking id
     * @return the booking detail
     * @throws com.railcab.train.common.TrainException 404 when unknown
     */
    TrainBookingItem detail(Long id);

    /**
     * @param page     one-based page, default 1
     * @param pageSize page size, default 10, max 100
     * @param status   All, Confirmed, Pending, Failed or Cancelled
     * @param query    free text matched by the repository filter
     * @param fromDate earliest journey date (yyyy-MM-dd)
     * @param toDate   latest journey date (yyyy-MM-dd)
     * @param travelClass   journey class code such as 3A (blank or All = every class)
     * @param paymentStatus Paid, Failed, Refunded or Pending (blank or All = every payment status)
     */
    record ListInput(Integer page, Integer pageSize, String status, String query, String fromDate, String toDate,
                     String travelClass, String paymentStatus) {
    }

    /**
     * @param status   All, Confirmed, Pending, Failed or Cancelled
     * @param query    free text
     * @param fromDate earliest journey date
     * @param toDate   latest journey date
     * @param travelClass   journey class code such as 3A (blank or All = every class)
     * @param paymentStatus Paid, Failed, Refunded or Pending (blank or All = every payment status)
     */
    record ExportInput(String status, String query, String fromDate, String toDate, String travelClass,
                       String paymentStatus) {
    }

    /**
     * @param headers column titles
     * @param rows    cells per row
     */
    record ExportOutput(List<String> headers, List<List<Object>> rows) {
    }
}
