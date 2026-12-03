package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.search.dto.PnrStatusResponse;
import com.railcab.train.station.StationDirectory;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/**
 * PNR status enquiry, enriched with station names. Also usable by reconciliation, booking and
 * cancellation, which only need the data (see {@link #fetchPnrStatus}).
 */
@Service
public class TrainPnrService {

    private final IrctcClient irctc;
    private final StationDirectory stationDirectory;

    public TrainPnrService(IrctcClient irctc, StationDirectory stationDirectory) {
        this.irctc = irctc;
        this.stationDirectory = stationDirectory;
    }

    /**
     * PNR status for the public endpoint.
     *
     * @param pnr 10 digit PNR (validated here as well)
     * @throws com.railcab.train.common.TrainException 400 for a malformed PNR; 504, 503 or 502 when IRCTC fails
     */
    public JsonNode lookup(String pnr) {
        String valid = SearchInputValidator.pnr(pnr);
        String url = irctc.properties().baseUrl() + SearchConstants.PATH_PNR + valid;
        IrctcResult result = irctc.getResult(url, null, SearchConstants.PNR_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            throw IrctcFailureMapper.toException(result, "fetching PNR status");
        }
        return enrich(result.body(), stationDirectory.codeToNameMap());
    }

    /**
     * PNR status as the documented DTO (the shape the controllers return). Unmodelled IRCTC fields are kept.
     *
     * @param pnr 10 digit PNR
     * @return the typed status
     * @throws com.railcab.train.common.TrainException 400 for a malformed PNR; 504, 503 or 502 when IRCTC fails
     */
    public PnrStatusResponse lookupStatus(String pnr) {
        return PnrStatusMapper.toResponse(lookup(pnr));
    }

    /**
     * PNR status for internal callers that treat "no data" uniformly.
     *
     * @return the enriched status, or {@code null} if the PNR is malformed or IRCTC gave no data
     */
    public JsonNode fetchPnrStatus(String pnr) {
        if (pnr == null || !SearchConstants.PNR.matcher(pnr.trim()).matches()) {
            return null;
        }
        String url = irctc.properties().baseUrl() + SearchConstants.PATH_PNR + pnr.trim();
        IrctcResult result = irctc.getResult(url, null, SearchConstants.PNR_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            return null;
        }
        return enrich(result.body(), stationDirectory.codeToNameMap());
    }

    /** Adds {@code *Name} fields next to the station code fields. Package-private for tests. */
    static JsonNode enrich(JsonNode data, Map<String, String> codeMap) {
        if (data.isObject()) {
            ObjectNode obj = (ObjectNode) data;
            addStationName(obj, codeMap, "sourceStation", "sourceStationName");
            addStationName(obj, codeMap, "destinationStation", "destinationStationName");
            addStationName(obj, codeMap, "reservationUpto", "reservationUptoName");
            addStationName(obj, codeMap, "boardingPoint", "boardingPointName");
        }
        return data;
    }

    private static void addStationName(ObjectNode obj, Map<String, String> codeMap, String codeField, String nameField) {
        JsonNode codeNode = obj.get(codeField);
        if (codeNode == null) {
            return;
        }
        if (!codeNode.isTextual()) {
            obj.set(nameField, codeNode);
            return;
        }
        String code = codeNode.asText();
        String resolved = codeMap.get(code.toUpperCase(Locale.ROOT));
        obj.put(nameField, resolved != null ? resolved : code);
    }
}
