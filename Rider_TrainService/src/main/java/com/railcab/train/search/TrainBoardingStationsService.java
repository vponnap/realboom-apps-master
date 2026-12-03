package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.railcab.train.irctc.ConcurrencyUtils;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.search.dto.BoardingStationItem;
import com.railcab.train.search.dto.BoardingStationsPayload;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Boarding stations of a train joined with the timings from its schedule. The boarding list and the
 * schedule are fetched in parallel; the boarding list is required, the schedule only adds timings.
 */
@Service
public class TrainBoardingStationsService {

    private final IrctcClient irctc;

    public TrainBoardingStationsService(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * All arguments must be validated (train number, YYYYMMDD date, station and class codes).
     *
     * @throws com.railcab.train.common.TrainException 504, 503 or 502 when the boarding list cannot be fetched
     */
    public BoardingStationsPayload fetch(String trainNo, String date, String fromStn, String toStn, String jClass) {
        String base = irctc.properties().baseUrl();
        String boardingUrl = base + SearchConstants.PATH_BOARDING + trainNo + "/" + date + "/" + fromStn + "/" + toStn + "/" + jClass;
        String scheduleUrl = base + SearchConstants.PATH_SCHEDULE + trainNo;

        List<Supplier<IrctcResult>> calls = List.of(
                () -> irctc.getResult(boardingUrl, null, SearchConstants.BOARDING_TIMEOUT),
                () -> irctc.getResult(scheduleUrl, Map.of("journeyDate", date), SearchConstants.BOARDING_TIMEOUT));
        List<IrctcResult> results = ConcurrencyUtils.runWithConcurrency(calls, 2);
        IrctcResult boarding = results.get(0);
        IrctcResult schedule = results.get(1);

        if (boarding == null || !boarding.isOk() || boarding.body() == null) {
            throw IrctcFailureMapper.toException(boarding, "fetching boarding stations");
        }
        JsonNode scheduleBody = schedule != null && schedule.isOk() ? schedule.body() : null;
        return new BoardingStationsPayload(trainNo, date, join(boarding.body(), scheduleBody));
    }

    /** Joins the IRCTC boarding list with the schedule timings. Package-private for tests. */
    static List<BoardingStationItem> join(JsonNode boardingData, JsonNode scheduleData) {
        JsonNode boardingList = boardingData.path("boardingStationList");
        JsonNode stationList = scheduleData != null ? scheduleData.path("stationList") : MissingNode.getInstance();

        Map<String, JsonNode> scheduleMap = new HashMap<>();
        Map<String, String> nameToCode = new HashMap<>();
        if (stationList.isArray()) {
            for (JsonNode s : stationList) {
                String code = JsonFields.textOrEmpty(s, "stationCode").trim().toUpperCase(Locale.ROOT);
                String name = JsonFields.textOrEmpty(s, "stationName").trim().toUpperCase(Locale.ROOT);
                if (!code.isEmpty()) {
                    scheduleMap.put(code, s);
                }
                if (!name.isEmpty() && !code.isEmpty()) {
                    nameToCode.put(name, code);
                }
            }
        }

        List<BoardingStationItem> result = new ArrayList<>();
        if (boardingList.isArray()) {
            for (JsonNode stn : boardingList) {
                String nameCode = JsonFields.textOrEmpty(stn, "stnNameCode").trim();
                String stationName = nameCode;
                String stationCode;
                int dash = nameCode.lastIndexOf('-');
                if (dash >= 0) {
                    stationCode = nameCode.substring(dash + 1).trim().toUpperCase(Locale.ROOT);
                    stationName = nameCode.substring(0, dash).trim();
                } else {
                    stationCode = nameToCode.get(nameCode.toUpperCase(Locale.ROOT));
                }
                JsonNode timing = stationCode != null ? scheduleMap.getOrDefault(stationCode, MissingNode.getInstance()) : MissingNode.getInstance();
                result.add(new BoardingStationItem(
                        stationName,
                        stationCode,
                        JsonFields.text(timing, "arrivalTime"),
                        JsonFields.text(timing, "departureTime"),
                        JsonFields.text(timing, "haltTime"),
                        timing.path("dayCount").isMissingNode() ? 1 : timing.path("dayCount").asInt(1)));
            }
        }
        return result;
    }
}
