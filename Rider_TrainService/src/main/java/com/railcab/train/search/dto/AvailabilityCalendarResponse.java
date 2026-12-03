package com.railcab.train.search.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Availability across the advance reservation period for one class and quota.
 *
 * @param trainNo         train number
 * @param fromStationCode boarding station code
 * @param toStationCode   destination station code
 * @param trainClass      class code (serialised as {@code class})
 * @param quota           quota code
 * @param startDate       first date as YYYYMMDD
 * @param maxARPDays      advance reservation period in days
 * @param availability    entries sorted by date
 * @param fare            total fare of the first window
 * @param baseFare        base fare of the first window
 * @param tatkalFare      tatkal fare of the first window
 */
public record AvailabilityCalendarResponse(
        String trainNo,
        String fromStationCode,
        String toStationCode,
        @JsonProperty("class") String trainClass,
        String quota,
        String startDate,
        int maxARPDays,
        List<AvailabilityEntry> availability,
        Money fare,
        Money baseFare,
        Money tatkalFare) {
}
