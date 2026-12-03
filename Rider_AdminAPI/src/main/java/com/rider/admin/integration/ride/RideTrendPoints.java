package com.rider.admin.integration.ride;


import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyJson;
import com.rider.admin.shared.money.MoneyDefaults;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.shared.exception.riderException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads RideService's trend answer without being strict about its shape. A day may come as text ("2026-11-07", or a full timestamp) or as a
 * date array ([2026,11,7]) the way RideService writes its other dates; a missing or null number is zero. A row with no readable day is left
 * out instead of failing the whole dashboard, and an answer that is not a list at all is reported as a bad gateway.
 */
final class RideTrendPoints {

    /** Characters of an ISO timestamp that make up its date part (yyyy-MM-dd). */
    private static final int ISO_DATE_LENGTH = 10;
    private static final int DATE_ARRAY_PARTS = 3;

    private RideTrendPoints() {
    }

    /**
     * @param body RideService's JSON answer; null or missing means no rows
     * @throws riderException (502) when the answer is present but is not a list
     */
    static List<RideTrendPoint> read(JsonNode body) {
        if (body == null || body.isMissingNode() || body.isNull()) {
            return List.of();
        }
        if (!body.isArray()) {
            throw new riderException("RideService answered the rides trend in a form the dashboard could not read", HttpStatus.BAD_GATEWAY);
        }
        List<RideTrendPoint> points = new ArrayList<>(body.size());
        for (JsonNode row : body) {
            String day = day(row.path("day"));
            if (day != null) {
                points.add(new RideTrendPoint(day, row.path("requested").asLong(0), row.path("completed").asLong(0),
                        row.path("cancelled").asLong(0), revenue(row.path("revenue"))));
            }
        }
        return points;
    }

    private static String day(JsonNode node) {
        try {
            if (node.isTextual() && node.asText().length() >= ISO_DATE_LENGTH) {
                return LocalDate.parse(node.asText().substring(0, ISO_DATE_LENGTH)).toString();
            }
            if (node.isArray() && node.size() >= DATE_ARRAY_PARTS && node.get(0).isInt() && node.get(1).isInt() && node.get(2).isInt()) {
                return LocalDate.of(node.get(0).asInt(), node.get(1).asInt(), node.get(2).asInt()).toString();
            }
        } catch (DateTimeException e) {
            return null;
        }
        return null;
    }

    /** The day's revenue in either shape ({code, value} or a legacy number / numeric text); zero when unreadable. */
    private static Money revenue(JsonNode node) {
        String code = MoneyDefaults.currency();
        try {
            Money read = MoneyJson.read(node, code, false);
            return read != null ? read : Money.of(BigDecimal.ZERO, code);
        } catch (IllegalArgumentException unreadable) {
            return Money.of(BigDecimal.ZERO, code);
        }
    }
}
