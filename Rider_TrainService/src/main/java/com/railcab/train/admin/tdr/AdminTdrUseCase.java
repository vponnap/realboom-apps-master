package com.railcab.train.admin.tdr;

import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.admin.tdr.dto.TdrFilingItem;
import com.railcab.train.common.PageResult;

import java.util.List;

/** Admin views of TDR: cancelled bookings awaiting refund, and the TDR requests filed with IRCTC. */
public interface AdminTdrUseCase {

    /** @return up to 200 cancelled bookings not yet refunded, newest first */
    List<TrainBookingItem> pending();

    /**
     * Lists persisted TDR filings.
     *
     * @param status optional TDR status filter, null for all
     * @param page   one-based page
     * @param size   page size (capped)
     * @return the page, newest first
     */
    PageResult<TdrFilingItem> filings(String status, int page, int size);
}
