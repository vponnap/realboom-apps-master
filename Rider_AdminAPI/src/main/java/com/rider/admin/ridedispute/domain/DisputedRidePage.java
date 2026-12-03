package com.rider.admin.ridedispute.domain;

import java.util.List;

/** One page of the dispute queue, newest first. */
public record DisputedRidePage(List<DisputedRide> content, long totalElements, int totalPages, int page, int size) {

    public DisputedRidePage {
        content = content == null ? List.of() : List.copyOf(content);
    }
}
