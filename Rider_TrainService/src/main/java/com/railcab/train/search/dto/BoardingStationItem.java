package com.railcab.train.search.dto;

/**
 * A station a passenger may board at, with its timings from the train schedule.
 *
 * @param stationName   station name
 * @param stationCode   station code, null when it could not be resolved
 * @param arrivalTime   arrival time or null
 * @param departureTime departure time or null
 * @param haltTime      halt time or null
 * @param dayCount      journey day on which the train reaches the station (1 when unknown)
 */
public record BoardingStationItem(
        String stationName,
        String stationCode,
        String arrivalTime,
        String departureTime,
        String haltTime,
        int dayCount) {
}
