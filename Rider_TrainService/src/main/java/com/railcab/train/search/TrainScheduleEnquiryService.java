package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Full timetable of a train, enriched with display fields (the IRCTC payload is passed through and
 * extended, so apps keep reading the original fields).
 */
@Service
public class TrainScheduleEnquiryService {

    private static final DateTimeFormatter BASIC = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final IrctcClient irctc;

    public TrainScheduleEnquiryService(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * @param trainNo validated train number
     * @param date    validated YYYYMMDD date, or {@code null}/blank for today (India time)
     * @throws TrainException 404 when IRCTC has no schedule; 504, 503 or 502 when IRCTC fails
     */
    public ObjectNode getSchedule(String trainNo, String date) {
        String day = date == null || date.isBlank()
                ? LocalDate.now(SearchConstants.INDIA_ZONE).format(BASIC)
                : date;

        String url = irctc.properties().baseUrl() + SearchConstants.PATH_SCHEDULE + trainNo;
        IrctcResult result = irctc.getResult(url, Map.of("journeyDate", day), SearchConstants.SCHEDULE_ENQUIRY_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            throw IrctcFailureMapper.toException(result, "fetching the train schedule");
        }
        return enrich(trainNo, day, result.body());
    }

    /** Adds the display fields to the IRCTC schedule. Package-private for tests. */
    static ObjectNode enrich(String trainNo, String date, JsonNode data) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        JsonNode stationListNode = data.path("stationList");
        if (!JsonFields.present(stationListNode)) {
            throw TrainException.notFound("Schedule not found for this train");
        }

        List<JsonNode> stationList = new ArrayList<>();
        if (stationListNode.isArray()) {
            stationListNode.forEach(stationList::add);
        }
        JsonNode first = stationList.isEmpty() ? MissingNode.getInstance() : stationList.get(0);
        JsonNode last = stationList.isEmpty() ? MissingNode.getInstance() : stationList.get(stationList.size() - 1);

        LocalDate dateObj = LocalDate.parse(date, BASIC);
        String journeyDateFormatted = SearchConstants.SCHEDULE_WEEKDAYS.get(dateObj.getDayOfWeek().getValue() % 7)
                + ", " + dateObj.getDayOfMonth() + " "
                + SearchConstants.SCHEDULE_MONTHS.get(dateObj.getMonthValue() - 1) + " " + dateObj.getYear();

        ArrayNode enriched = f.arrayNode();
        for (JsonNode s : stationList) {
            ObjectNode e = s.isObject() ? ((ObjectNode) s).deepCopy() : f.objectNode();
            String arrival = JsonFields.text(s, "arrivalTime");
            e.put("arrivalDisplay", arrival == null || arrival.equals("SOURCE") ? "N.A" : arrival);
            String departure = JsonFields.text(s, "departureTime");
            e.put("departureDisplay", departure == null || departure.equals("DESTINATION") ? "N.A" : departure);

            JsonNode dayCount = s.path("dayCount");
            if (JsonFields.present(dayCount)) {
                e.put("dayDisplay", "Day-" + dayCount.asText());
            } else {
                e.putNull("dayDisplay");
            }

            String name = JsonFields.text(s, "stationName");
            String code = JsonFields.text(s, "stationCode");
            e.put("stationDisplay", name != null ? name + " - " + code : code);
            enriched.add(e);
        }

        ObjectNode out = data.isObject() ? ((ObjectNode) data).deepCopy() : f.objectNode();
        out.set("stationList", enriched);
        out.put("trainNo", trainNo);
        out.set("trainName", data.has("trainName") ? data.get("trainName") : NullNode.getInstance());
        out.put("fromStationCode", JsonFields.text(first, "stationCode"));
        out.put("fromStationName", JsonFields.text(first, "stationName"));
        out.put("toStationCode", JsonFields.text(last, "stationCode"));
        out.put("toStationName", JsonFields.text(last, "stationName"));
        out.put("journeyDate", date);
        out.put("journeyDateFormatted", journeyDateFormatted);
        return out;
    }
}
