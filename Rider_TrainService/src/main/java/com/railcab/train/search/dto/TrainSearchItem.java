package com.railcab.train.search.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * One train in the search results. {@code partial} is only ever {@code true} (a train whose details
 * could not be completed before the search deadline) and is omitted from the JSON otherwise.
 */
public record TrainSearchItem(
        String trainNo,
        String trainName,
        Double distance,
        String fromStationCode,
        String toStationCode,
        List<String> availableClasses,
        String startTime,
        String endTime,
        String startDate,
        String endDate,
        Integer travelDurationMinutes,
        String travelDurationText,
        List<String> runningDays,
        Double rating,
        List<ClassData> classes,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean partial,
        String fromStationName,
        String toStationName) {
}
