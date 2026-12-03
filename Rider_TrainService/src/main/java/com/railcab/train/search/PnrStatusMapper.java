package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.search.dto.PnrPassengerItem;
import com.railcab.train.search.dto.PnrStatusResponse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns IRCTC's (station-enriched) PNR JSON into {@link PnrStatusResponse}. Tolerant by design: a missing or oddly
 * typed field becomes null, and any field that is not modelled is carried over unchanged.
 */
public final class PnrStatusMapper {

    private static final Set<String> STATUS_FIELDS = Set.of("pnrNumber", "journeyDate", "trainNumber", "trainName",
            "journeyClass", "sourceStation", "sourceStationName", "destinationStation", "destinationStationName",
            "reservationUpto", "reservationUptoName", "boardingPoint", "boardingPointName", "chartStatus",
            "numberOfpassenger", "numberOfPassengers", "passengerList");
    private static final Set<String> PASSENGER_FIELDS = Set.of("passengerSerialNumber", "bookingStatus", "currentStatus",
            "bookingCoachId", "bookingBerthNo", "bookingBerthCode", "currentCoachId", "currentBerthNo", "currentBerthCode");

    /** Used only to turn leftover nodes into plain maps/lists, so output does not depend on the web layer's Jackson. */
    private static final ObjectMapper CONVERTER = new ObjectMapper();

    private PnrStatusMapper() {
    }

    /**
     * @param raw IRCTC's PNR enquiry body after station enrichment
     * @return the typed response
     */
    public static PnrStatusResponse toResponse(JsonNode raw) {
        List<PnrPassengerItem> passengers = new ArrayList<>();
        JsonNode list = raw.get("passengerList");
        if (list != null && list.isArray()) {
            list.forEach(p -> passengers.add(passenger(p)));
        }
        return new PnrStatusResponse(
                text(raw, "pnrNumber"), text(raw, "journeyDate"), text(raw, "trainNumber"), text(raw, "trainName"),
                text(raw, "journeyClass"), text(raw, "sourceStation"), text(raw, "sourceStationName"),
                text(raw, "destinationStation"), text(raw, "destinationStationName"), text(raw, "reservationUpto"),
                text(raw, "reservationUptoName"), text(raw, "boardingPoint"), text(raw, "boardingPointName"),
                text(raw, "chartStatus"), count(raw), list != null && list.isArray() ? passengers : null,
                extras(raw, STATUS_FIELDS));
    }

    private static PnrPassengerItem passenger(JsonNode p) {
        return new PnrPassengerItem(text(p, "passengerSerialNumber"), text(p, "bookingStatus"), text(p, "currentStatus"),
                text(p, "bookingCoachId"), text(p, "bookingBerthNo"), text(p, "bookingBerthCode"),
                text(p, "currentCoachId"), text(p, "currentBerthNo"), text(p, "currentBerthCode"),
                extras(p, PASSENGER_FIELDS));
    }

    private static Integer count(JsonNode raw) {
        JsonNode n = raw.hasNonNull("numberOfpassenger") ? raw.get("numberOfpassenger") : raw.get("numberOfPassengers");
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.canConvertToInt()) {
            return n.asInt();
        }
        try {
            return Integer.valueOf(n.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node == null ? null : node.get(field);
        if (v == null || v.isNull() || v.isContainerNode()) {
            return null;
        }
        return v.asText();
    }

    private static Map<String, Object> extras(JsonNode node, Set<String> modelled) {
        Map<String, Object> extra = new LinkedHashMap<>();
        node.fields().forEachRemaining(e -> {
            boolean modelledScalar = modelled.contains(e.getKey()) && !"passengerList".equals(e.getKey())
                    && !e.getValue().isContainerNode();
            boolean modelledList = "passengerList".equals(e.getKey()) && e.getValue().isArray();
            if (!modelledScalar && !modelledList) {
                extra.put(e.getKey(), CONVERTER.convertValue(e.getValue(), Object.class));
            }
        });
        return extra;
    }
}
