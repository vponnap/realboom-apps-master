package com.railcab.train.admin.vikalp;

import com.railcab.train.admin.vikalp.dto.VikalpAllotmentItem;
import com.railcab.train.common.PageResult;

/** Admin list of bookings that opted for Vikalp. */
public interface AdminVikalpUseCase {

    /**
     * Lists bookings currently in the Vikalp-opted state, newest first.
     *
     * @param page one-based page
     * @param size page size (capped)
     * @return the page
     */
    PageResult<VikalpAllotmentItem> list(int page, int size);
}
