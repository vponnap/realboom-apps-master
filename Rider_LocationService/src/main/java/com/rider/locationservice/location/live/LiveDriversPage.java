package com.rider.locationservice.location.live;

import java.util.List;

/**
 * One page of live drivers.
 *
 * @param page                zero-based page index served
 * @param size                page size served
 * @param total               drivers live at query time (before paging)
 * @param activeWithinSeconds the activity window applied
 * @param generatedAtMs       server time of the snapshot
 */
public record LiveDriversPage(List<LiveDriver> items, int page, int size, long total,
                              int activeWithinSeconds, long generatedAtMs) {
}
