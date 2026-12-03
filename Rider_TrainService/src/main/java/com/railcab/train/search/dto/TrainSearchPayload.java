package com.railcab.train.search.dto;

import java.util.List;

/**
 * Body of the search response.
 *
 * @param data trains sorted by departure time
 * @param meta summary of the run
 */
public record TrainSearchPayload(List<TrainSearchItem> data, TrainSearchMeta meta) {
}
