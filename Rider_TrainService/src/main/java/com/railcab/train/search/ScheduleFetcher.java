package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.irctc.IrctcCache;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Station timetable and running days of a train, cached for 2 hours. Best effort: it is used to
 * enrich search results, so any failure returns {@code null} and the search continues without it.
 */
@Component
public class ScheduleFetcher {

    private static final List<String> RUN_FIELDS = List.of(
            "trainRunsOnMon", "trainRunsOnTue", "trainRunsOnWed", "trainRunsOnThu",
            "trainRunsOnFri", "trainRunsOnSat", "trainRunsOnSun");

    private final IrctcClient irctc;
    private final IrctcCache<ScheduleData> cache = new IrctcCache<>(SearchConstants.SCHEDULE_TTL);

    public ScheduleFetcher(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * One stop of the timetable.
     */
    public record StationEntry(
            String stationCode,
            String stationName,
            String departureTime,
            String arrivalTime,
            Integer dayCount,
            Integer stnSerialNumber,
            String status) {
    }

    /**
     * Timetable plus the weekdays the train runs ("Mon".."Sun").
     */
    public record ScheduleData(List<StationEntry> stationList, List<String> runningDays) {
    }

    /**
     * @param trainNo validated train number
     * @param date    validated YYYYMMDD date
     * @return the schedule, or {@code null} when IRCTC gave none
     */
    public ScheduleData fetch(String trainNo, String date) {
        String key = "schedule:" + trainNo + ":" + date;
        ScheduleData cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        String url = irctc.properties().baseUrl() + SearchConstants.PATH_SCHEDULE + trainNo;
        IrctcResult result = irctc.getResult(url, Map.of("journeyDate", date), SearchConstants.SCHEDULE_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            return null;
        }
        ScheduleData data = parse(result.body());
        if (data != null) {
            cache.set(key, data);
        }
        return data;
    }

    /** Parses a schedule; null when there is no station list. Package-private for tests. */
    static ScheduleData parse(JsonNode resp) {
        JsonNode list = resp.path("stationList");
        if (!list.isArray()) {
            return null;
        }
        List<StationEntry> stations = new ArrayList<>();
        for (JsonNode s : list) {
            stations.add(new StationEntry(
                    JsonFields.text(s, "stationCode"),
                    JsonFields.text(s, "stationName"),
                    JsonFields.text(s, "departureTime"),
                    JsonFields.text(s, "arrivalTime"),
                    JsonFields.integer(s, "dayCount"),
                    JsonFields.integer(s, "stnSerialNumber"),
                    JsonFields.text(s, "status")));
        }
        List<String> days = new ArrayList<>();
        for (int i = 0; i < RUN_FIELDS.size(); i++) {
            if ("Y".equals(JsonFields.text(resp, RUN_FIELDS.get(i)))) {
                days.add(SearchConstants.DAY_ABBREVIATIONS.get(i));
            }
        }
        return new ScheduleData(stations, days);
    }
}
