package com.railcab.train.admin.account.dto;

import java.util.List;

/** One page of linked IRCTC accounts with the unfiltered tab counts (one-based {@code page}). */
public record IrctcAccountAdminListResponse(List<IrctcAccountAdminItem> items, long total, int page, int pageSize,
                                            StatusCounts statusCounts) {

    /** Counts per tab; capitalised names are the JSON keys the admin tabs read. */
    public record StatusCounts(long All, long Active, long Deleted) {
    }
}
