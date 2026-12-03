package com.railcab.train.search.dto;

import java.util.List;

/**
 * Real-time availability of a single train.
 *
 * @param trainNo         train number
 * @param fromStationCode boarding station code
 * @param toStationCode   destination station code
 * @param date            journey date as YYYYMMDD
 * @param classes         availability per class
 */
public record TrainAvailabilityResponse(
        String trainNo,
        String fromStationCode,
        String toStationCode,
        String date,
        List<ClassData> classes) {
}
