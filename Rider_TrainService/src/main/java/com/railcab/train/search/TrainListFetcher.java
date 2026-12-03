package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.irctc.IrctcCache;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The "trains between two stations on a date" IRCTC call, cached for 10 minutes. IRCTC failures are
 * thrown (timeout 504, circuit open 503, other 502) rather than hidden as an empty list; an empty
 * answer from IRCTC is an empty list.
 *
 * <p>Entries whose train number, station codes or class codes are not well formed are dropped,
 * because those values are later placed into IRCTC URLs.
 */
@Component
public class TrainListFetcher {

    private final IrctcClient irctc;
    private final IrctcCache<List<TrainListItem>> cache = new IrctcCache<>(SearchConstants.TRAIN_LIST_TTL);

    public TrainListFetcher(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * One train of the list.
     *
     * @param trainNumber  train number
     * @param trainName    train name
     * @param fromStnCode  boarding station code
     * @param toStnCode    destination station code
     * @param avlClasses   classes the train offers
     * @param departureTime departure time at the boarding station
     * @param arrivalTime  arrival time at the destination
     * @param duration     IRCTC duration text "H:MM"
     * @param distance     distance in km
     */
    public record TrainListItem(
            String trainNumber,
            String trainName,
            String fromStnCode,
            String toStnCode,
            List<String> avlClasses,
            String departureTime,
            String arrivalTime,
            String duration,
            Double distance) {
    }

    /**
     * Lists trains. Inputs must already be validated.
     *
     * @throws com.railcab.train.common.TrainException when IRCTC cannot be reached
     */
    public List<TrainListItem> fetch(String frm, String to, String date) {
        String key = "trains:" + frm + ":" + to + ":" + date;
        List<TrainListItem> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }

        String url = irctc.properties().baseUrl() + SearchConstants.PATH_TRAINS_BETWEEN + frm + "/" + to + "/" + date;
        IrctcResult result = irctc.getResult(url, null, SearchConstants.TRAIN_LIST_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            throw IrctcFailureMapper.toException(result, "searching trains");
        }
        List<TrainListItem> trains = parse(result.body());
        cache.set(key, trains);
        return trains;
    }

    /** Parses the {@code trainBtwnStnsList} array, skipping malformed entries. Package-private for tests. */
    static List<TrainListItem> parse(JsonNode resp) {
        JsonNode listNode = resp.path("trainBtwnStnsList");
        List<TrainListItem> trains = new ArrayList<>();
        if (!listNode.isArray()) {
            return trains;
        }
        for (JsonNode n : listNode) {
            String trainNo = JsonFields.text(n, "trainNumber");
            if (trainNo == null || !SearchConstants.TRAIN_NO.matcher(trainNo.trim()).matches()) {
                continue;
            }
            List<String> classes = new ArrayList<>();
            JsonNode cls = n.path("avlClasses");
            if (cls.isArray()) {
                for (JsonNode c : cls) {
                    String code = c.asText("").trim().toUpperCase();
                    if (SearchConstants.TRAIN_CLASS.matcher(code).matches()) {
                        classes.add(code);
                    }
                }
            }
            trains.add(new TrainListItem(
                    trainNo.trim(),
                    JsonFields.text(n, "trainName"),
                    validStation(JsonFields.text(n, "fromStnCode")),
                    validStation(JsonFields.text(n, "toStnCode")),
                    classes,
                    JsonFields.text(n, "departureTime"),
                    JsonFields.text(n, "arrivalTime"),
                    JsonFields.text(n, "duration"),
                    JsonFields.number(n, "distance")));
        }
        return trains;
    }

    private static String validStation(String code) {
        if (code == null) {
            return null;
        }
        String c = code.trim().toUpperCase();
        return SearchConstants.STATION_CODE.matcher(c).matches() ? c : null;
    }
}
