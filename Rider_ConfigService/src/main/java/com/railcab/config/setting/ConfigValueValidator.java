package com.railcab.config.setting;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.ConfigException;
import com.railcab.config.definition.persistence.ConfigDefinition;

/**
 * Validates and normalises a raw value against its definition: type, min/max, enum membership, and the content
 * rules of the radius JSON settings ({@link SearchRadiusValueValidator}) and of the contact and address STRING
 * settings ({@link StringSettingValidator}). Normalising makes
 * equal values compare equal as text ({@code "20.0"} and {@code "20"} both become {@code 20}, JSON is canonical).
 * Messages state what is expected, never echo the value (HIGH settings must not leak into responses or logs).
 */
@Component
public class ConfigValueValidator {

    private final ObjectMapper objectMapper;
    private final SearchRadiusValueValidator searchRadius;
    private final StringSettingValidator strings;

    public ConfigValueValidator(ObjectMapper objectMapper, SearchRadiusValueValidator searchRadius,
                                StringSettingValidator strings) {
        this.objectMapper = objectMapper;
        this.searchRadius = searchRadius;
        this.strings = strings;
    }

    /**
     * Checks {@code raw} against {@code definition}.
     *
     * @return the normalised value to store
     * @throws ConfigException 400 with a clear message when the value is not acceptable
     */
    public String validate(ConfigDefinition definition, String raw) {
        String key = definition.getSettingKey();
        if (raw == null) {
            throw new ConfigException("A value is required for setting " + key);
        }
        if (raw.length() > SettingConstants.MAX_VALUE_LENGTH) {
            throw new ConfigException("The value for setting " + key + " is longer than " + SettingConstants.MAX_VALUE_LENGTH + " characters");
        }
        return switch (definition.getValueType()) {
            case INT -> integer(definition, raw, false);
            case DURATION_SECONDS -> integer(definition, raw, true);
            case DECIMAL -> decimal(definition, raw);
            case BOOLEAN -> bool(definition, raw);
            case ENUM -> enumeration(definition, raw);
            case STRING -> string(definition, raw);
            case JSON -> json(definition, raw);
        };
    }

    private String integer(ConfigDefinition d, String raw, boolean duration) {
        long value;
        try {
            value = Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be a whole number" + range(d));
        }
        if (duration && value < 0) {
            throw new ConfigException("Setting " + d.getSettingKey() + " is a duration in seconds and cannot be negative");
        }
        BigDecimal v = BigDecimal.valueOf(value);
        checkRange(d, v);
        return Long.toString(value);
    }

    private String decimal(ConfigDefinition d, String raw) {
        BigDecimal value;
        try {
            value = new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be a number" + range(d));
        }
        checkRange(d, value);
        return plain(value);
    }

    private String bool(ConfigDefinition d, String raw) {
        String v = raw.trim().toLowerCase();
        if (!v.equals("true") && !v.equals("false")) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be true or false");
        }
        return v;
    }

    private String enumeration(ConfigDefinition d, String raw) {
        List<String> allowed = enumValues(d);
        String v = raw.trim();
        if (!allowed.contains(v)) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be one of " + allowed);
        }
        return v;
    }

    private String string(ConfigDefinition d, String raw) {
        BigDecimal length = BigDecimal.valueOf(raw.length());
        if (d.getMinValue() != null && length.compareTo(new BigDecimal(d.getMinValue())) < 0) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be at least " + d.getMinValue() + " characters long");
        }
        if (d.getMaxValue() != null && length.compareTo(new BigDecimal(d.getMaxValue())) > 0) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be at most " + d.getMaxValue() + " characters long");
        }
        strings.validate(d.getSettingKey(), raw); // phone, email and address formats of the contact/link settings
        return raw;
    }

    private String json(ConfigDefinition d, String raw) {
        try {
            JsonNode node = objectMapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(raw);
            if (node == null || node.isMissingNode()) {
                throw new ConfigException("Setting " + d.getSettingKey() + " must be valid JSON");
            }
            searchRadius.validate(d.getSettingKey(), node); // content rules of the radius settings
            return node.toString(); // compact; numbers keep their written form
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new ConfigException("Setting " + d.getSettingKey() + " must be valid JSON");
        }
    }

    /** The allowed values of an ENUM definition. */
    public static List<String> enumValues(ConfigDefinition d) {
        if (d.getEnumValues() == null || d.getEnumValues().isBlank()) {
            return List.of();
        }
        return Arrays.stream(d.getEnumValues().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private void checkRange(ConfigDefinition d, BigDecimal value) {
        if (d.getMinValue() != null && value.compareTo(new BigDecimal(d.getMinValue())) < 0) {
            throw new ConfigException("Setting " + d.getSettingKey() + " is below the minimum" + range(d));
        }
        if (d.getMaxValue() != null && value.compareTo(new BigDecimal(d.getMaxValue())) > 0) {
            throw new ConfigException("Setting " + d.getSettingKey() + " is above the maximum" + range(d));
        }
    }

    private String range(ConfigDefinition d) {
        if (d.getMinValue() == null && d.getMaxValue() == null) {
            return "";
        }
        String unit = d.getUnit() == null ? "" : " " + d.getUnit();
        return " (allowed " + (d.getMinValue() == null ? "any" : d.getMinValue()) + " to "
                + (d.getMaxValue() == null ? "any" : d.getMaxValue()) + unit + ")";
    }

    /** Plain (non scientific) text of a decimal without trailing zeros. */
    static String plain(BigDecimal value) {
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }
}
