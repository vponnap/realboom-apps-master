package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.Inputs;
import com.railcab.wallet.application.WalletQueryService;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/** Parses query-string time windows and paging. */
final class WebInputs {

    private WebInputs() {
    }

    /**
     * @param from ISO instant ({@code 2026-10-01T00:00:00Z}) or ISO date ({@code 2026-10-01}, start of day UTC)
     * @param to   ISO instant (exclusive) or ISO date (inclusive: the whole day is included)
     * @return the window; VALIDATION_ERROR for an unreadable value or from after to
     */
    static WalletQueryService.Window window(String from, String to) {
        Instant start = parse(from, "from", false);
        Instant end = parse(to, "to", true);
        if (start != null && end != null && !end.isAfter(start)) {
            throw Inputs.invalid("to must be after from");
        }
        return new WalletQueryService.Window(start, end);
    }

    static WalletQueryService.Paging paging(Integer page, Integer size) {
        return WalletQueryService.Paging.of(page, size);
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Instant parse(String value, String field, boolean endOfDay) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        try {
            if (v.length() == 10) {
                LocalDate date = LocalDate.parse(v);
                return (endOfDay ? date.plusDays(1) : date).atStartOfDay().toInstant(ZoneOffset.UTC);
            }
            return Instant.parse(v);
        } catch (DateTimeParseException e) {
            throw Inputs.invalid(field + " must be an ISO-8601 instant or date");
        }
    }
}
