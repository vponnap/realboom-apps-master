package com.railcab.train.search.dto;

import java.util.List;

/**
 * Boarding stations of a train.
 *
 * @param trainNo        train number
 * @param journeyDate    journey date as YYYYMMDD
 * @param boardingPoints boarding stations in IRCTC order
 */
public record BoardingStationsPayload(String trainNo, String journeyDate, List<BoardingStationItem> boardingPoints) {
}
