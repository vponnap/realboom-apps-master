package com.railcab.train.search;

import com.railcab.train.search.dto.TrainAvailabilityResponse;
import com.railcab.train.search.dto.TrainSearchPayload;

import java.util.List;

/**
 * Train search and single-train availability. Inputs are expected to be validated (see
 * {@link SearchInputValidator}); outputs are the response DTOs.
 */
public interface TrainSearchUseCase {

    /**
     * Trains between two stations with schedule and per-quota availability.
     *
     * @param input search criteria
     * @return trains sorted by departure time with a run summary
     * @throws com.railcab.train.common.TrainException when IRCTC cannot list the trains
     */
    TrainSearchPayload search(SearchInput input);

    /**
     * Real-time availability of one train.
     *
     * @param input train and journey
     * @return availability per class and quota
     * @throws com.railcab.train.common.TrainException 404 when the train does not run the route that day
     */
    TrainAvailabilityResponse availability(AvailabilityInput input);

    /**
     * @param from            boarding station code
     * @param to              destination station code
     * @param date            YYYYMMDD
     * @param quotas          quota codes
     * @param hideUnavailable drop quotas IRCTC confirmed as not bookable
     */
    record SearchInput(String from, String to, String date, List<String> quotas, boolean hideUnavailable) {
    }

    /**
     * @param trainNo train number
     * @param from    boarding station code
     * @param to      destination station code
     * @param date    YYYYMMDD
     * @param quotas  quota codes
     * @param refresh bypass the availability cache
     */
    record AvailabilityInput(String trainNo, String from, String to, String date, List<String> quotas, boolean refresh) {
    }
}
