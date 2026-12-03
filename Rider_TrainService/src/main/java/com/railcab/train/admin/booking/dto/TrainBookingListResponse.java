package com.railcab.train.admin.booking.dto;

import java.util.List;

/** One page of the admin booking list with the unfiltered tab counts. */
public record TrainBookingListResponse(List<TrainBookingItem> items, long total, int page, int pageSize,
                                       StatusCounts statusCounts) {

    /** Counts per display status; capitalised names are the JSON keys the admin tabs read. */
    public record StatusCounts(long All, long Confirmed, long Pending, long Failed, long Cancelled) {
    }
}
