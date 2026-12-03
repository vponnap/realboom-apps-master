package com.railcab.searchsync.domain.document;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The generic slots of a search document, as Rider_SearchAPI defines them (text1..15, amount1..5, number1..5,
 * date1..5, datetime1..5, plus {@code createdAt}). The owner key is not a mappable slot: the engine fills it from the
 * job's tenant column.
 */
public final class SearchSlots {

    /** The kinds of slot, which decide the type a value must have. */
    public enum Kind {
        TEXT, AMOUNT, NUMBER, DATE, DATETIME, CREATED_AT;

        /** Whether values of this kind are ISO-8601 instant strings. */
        public boolean isInstant() {
            return this == DATE || this == DATETIME || this == CREATED_AT;
        }
    }

    public static final String CREATED_AT = "createdAt";
    public static final String OWNER_KEY = "ownerKey";

    private static final Pattern SLOT = Pattern.compile("^(text|amount|number|datetime|date)([1-9][0-9]?)$");

    /** Every mappable slot name, in the order SearchAPI lists them. */
    public static final List<String> ALL = allSlots();

    private SearchSlots() {
    }

    /** The kind of a slot name, or empty when the name is not a mappable slot. */
    public static Optional<Kind> kindOf(String slot) {
        if (CREATED_AT.equals(slot)) {
            return Optional.of(Kind.CREATED_AT);
        }
        if (slot == null) {
            return Optional.empty();
        }
        Matcher m = SLOT.matcher(slot);
        if (!m.matches()) {
            return Optional.empty();
        }
        int index = Integer.parseInt(m.group(2));
        return switch (m.group(1)) {
            case "text" -> index <= 15 ? Optional.of(Kind.TEXT) : Optional.empty();
            case "amount" -> index <= 5 ? Optional.of(Kind.AMOUNT) : Optional.empty();
            case "number" -> index <= 5 ? Optional.of(Kind.NUMBER) : Optional.empty();
            case "date" -> index <= 5 ? Optional.of(Kind.DATE) : Optional.empty();
            case "datetime" -> index <= 5 ? Optional.of(Kind.DATETIME) : Optional.empty();
            default -> Optional.empty();
        };
    }

    private static List<String> allSlots() {
        List<String> names = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            names.add("text" + i);
        }
        for (int i = 1; i <= 5; i++) {
            names.add("amount" + i);
        }
        for (int i = 1; i <= 5; i++) {
            names.add("number" + i);
        }
        for (int i = 1; i <= 5; i++) {
            names.add("date" + i);
        }
        for (int i = 1; i <= 5; i++) {
            names.add("datetime" + i);
        }
        return Collections.unmodifiableList(names);
    }
}
