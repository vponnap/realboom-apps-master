package com.railcab.searchsync.application.mapping;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.rules.ValueTransformer;
import com.railcab.searchsync.domain.rules.Values;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Applies a {@link FieldMapping}'s transform to the values read from the source. The results are the same kinds of value
 * the owning services put in their {@code getSearchIndexFields()} maps: strings, numbers and ISO-8601 instant strings.
 * Null means "no value" and the slot is left out.
 */
public final class TransformEngine {

    private final Map<String, ValueTransformer> custom;

    public TransformEngine(Map<String, ValueTransformer> custom) {
        this.custom = custom == null ? Map.of() : Map.copyOf(custom);
    }

    /** Computes a mapping's value from its source values (one entry per {@code from}, in order). */
    public Object apply(FieldMapping mapping, List<Object> values) {
        Object result = switch (mapping.transform()) {
            case COPY -> copy(first(values));
            case TO_STRING -> Values.asText(first(values));
            case LOWERCASE -> text(first(values)) == null ? null : text(first(values)).toLowerCase(Locale.ROOT);
            case UPPERCASE -> text(first(values)) == null ? null : text(first(values)).toUpperCase(Locale.ROOT);
            case TRIM -> blankToNull(text(first(values)) == null ? null : text(first(values)).trim());
            case CONCAT -> concat(values, mapping.separator());
            case PHONE_DIGITS -> phoneDigits(values);
            case FULL_NAME -> fullName(values);
            case JOIN -> join(first(values), mapping.separator());
            case FIRST -> firstElement(first(values));
            case TO_INSTANT -> toInstant(first(values), zone(mapping));
            case START_OF_DAY_UTC -> startOfDayUtc(first(values), zone(mapping));
            case MASK -> mask(text(first(values)), mapping.keep());
            case CONSTANT -> null;
            case LOOKUP -> lookup(mapping, first(values));
            case CUSTOM -> custom(mapping, values);
        };
        if (isEmpty(result) && mapping.defaultValue() != null) {
            return mapping.defaultValue();
        }
        return result;
    }

    private static String lookup(FieldMapping mapping, Object value) {
        String text = Values.asText(value);
        return text == null ? null : mapping.lookup().get(text);
    }

    private Object custom(FieldMapping mapping, List<Object> values) {
        ValueTransformer transformer = custom.get(mapping.custom());
        if (transformer == null) {
            throw new InvalidJobException("mapping " + mapping.to() + ": no transformer registered as '" + mapping.custom() + "'");
        }
        return transformer.transform(values);
    }

    private static Object copy(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number || value instanceof String) {
            return value instanceof java.math.BigDecimal bd ? bd : value;
        }
        return Values.asText(value);
    }

    private static String text(Object value) {
        return Values.asText(value);
    }

    private static Object first(List<Object> values) {
        return values.isEmpty() ? null : values.get(0);
    }

    private static String concat(List<Object> values, String separator) {
        String sep = separator == null ? "" : separator;
        List<String> parts = new ArrayList<>();
        for (Object value : values) {
            String text = Values.asText(value);
            if (text != null) {
                parts.add(text);
            }
        }
        return parts.isEmpty() ? null : String.join(sep, parts);
    }

    /** Port of {@code RPhoneNumber.getConcatString}: country code then number, digits only; null when there is neither. */
    private static String phoneDigits(List<Object> values) {
        Object country = values.size() > 1 ? values.get(0) : null;
        Object number = values.size() > 1 ? values.get(1) : first(values);
        if (country == null && number == null) {
            return null;
        }
        String joined = (country == null ? "" : Values.asText(country)) + (number == null ? "" : Values.asText(number));
        return joined.replaceAll(MappingConstants.NON_DIGITS_REGEX, "");
    }

    /** Port of {@code RName.getFullName}: first + space, middle + space, last; null when there is no name at all. */
    private static String fullName(List<Object> values) {
        Object first = values.size() > 0 ? values.get(0) : null;
        Object middle = values.size() > 1 ? values.get(1) : null;
        Object last = values.size() > 2 ? values.get(2) : null;
        if (first == null && middle == null && last == null) {
            return null;
        }
        return namePart(first, true) + namePart(middle, true) + namePart(last, false);
    }

    private static String namePart(Object value, boolean trailingSpace) {
        String text = value == null ? "" : Values.asText(value);
        return trailingSpace && !text.isBlank() ? text + " " : text;
    }

    private static String join(Object value, String separator) {
        String sep = separator == null ? MappingConstants.DEFAULT_JOIN_SEPARATOR : separator;
        if (value == null) {
            return null;
        }
        if (value instanceof Collection<?> collection) {
            if (collection.isEmpty()) {
                return null;
            }
            return collection.stream().filter(Objects::nonNull).map(Values::asText).collect(Collectors.joining(sep));
        }
        if (value instanceof Object[] array) {
            return array.length == 0 ? null : java.util.Arrays.stream(array).filter(Objects::nonNull).map(Values::asText)
                    .collect(Collectors.joining(sep));
        }
        return blankToNull(Values.asText(value));
    }

    private static Object firstElement(Object value) {
        if (value instanceof Collection<?> collection) {
            return collection.isEmpty() ? null : copy(collection.iterator().next());
        }
        if (value instanceof Object[] array) {
            return array.length == 0 ? null : copy(array[0]);
        }
        return copy(value);
    }

    private static String toInstant(Object value, ZoneId zone) {
        if (value == null || (value instanceof CharSequence cs && cs.toString().isBlank())) {
            return null;
        }
        return Values.toInstant(value, zone).toString();
    }

    /** A date as the instant at the start of that day in UTC (the form SearchAPI stores and compares for a birth date). */
    private static String startOfDayUtc(Object value, ZoneId zone) {
        if (value == null || (value instanceof CharSequence cs && cs.toString().isBlank())) {
            return null;
        }
        return Values.toLocalDate(value, zone).atStartOfDay(ZoneId.of(MappingConstants.DEFAULT_ZONE)).toInstant().toString();
    }

    private static String mask(String value, int keep) {
        if (value == null) {
            return null;
        }
        int visible = Math.min(Math.max(keep, 0), value.length());
        return String.valueOf(MappingConstants.MASK_CHARACTER).repeat(value.length() - visible) + value.substring(value.length() - visible);
    }

    private static ZoneId zone(FieldMapping mapping) {
        try {
            return ZoneId.of(mapping.zone() == null || mapping.zone().isBlank() ? MappingConstants.DEFAULT_ZONE : mapping.zone());
        } catch (java.time.DateTimeException e) {
            throw new InvalidJobException("mapping " + mapping.to() + ": unknown zone '" + mapping.zone() + "'");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static boolean isEmpty(Object value) {
        return value == null || (value instanceof CharSequence cs && cs.toString().isBlank());
    }
}
