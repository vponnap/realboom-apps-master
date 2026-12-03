package com.railcab.train.search.dto;

import java.util.List;

/**
 * Summary of one search run: counts, completeness and timing.
 */
public record TrainSearchMeta(
        int totalTrains,
        int returnedTrains,
        int trainsWithData,
        int trainsWithSchedule,
        int trainsWithPartialData,
        int totalClasses,
        int classesWithData,
        int classesWithoutData,
        String dataCompleteness,
        String responseTime,
        String from,
        String to,
        String date,
        List<String> quotas,
        boolean cached) {
}
