package com.railcab.config.catalog;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.setting.ConfigValueValidator;

/**
 * Reads and validates the catalog file. Every problem is collected, so one startup failure lists all of them.
 * The file format is documented in {@code docs/CONFIG_SERVICE.md}.
 */
@Component
public class CatalogParser {

    /** Allowed shape of a setting key: dotted camelCase words, e.g. {@code ride.startOtp.maxAttempts}. */
    static final Pattern KEY = Pattern.compile("^[a-z][a-zA-Z0-9]*(\\.[a-zA-Z0-9]+)+$");

    private final ObjectMapper objectMapper;
    private final ConfigValueValidator validator;

    public CatalogParser(ObjectMapper objectMapper, ConfigValueValidator validator) {
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    /**
     * Parses and validates a catalog.
     *
     * @throws IllegalStateException listing every problem found
     */
    public List<CatalogEntry> parse(InputStream in) {
        JsonNode root;
        try {
            root = objectMapper.readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("Config catalog is not valid JSON: " + e.getMessage(), e);
        }
        JsonNode defs = root == null ? null : root.get("definitions");
        if (defs == null || !defs.isArray()) {
            throw new IllegalStateException("Config catalog must contain a \"definitions\" array");
        }
        List<String> problems = new ArrayList<>();
        List<CatalogEntry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int index = 0;
        for (JsonNode node : defs) {
            String where = "definitions[" + index++ + "]" + (node.hasNonNull("key") ? " (" + node.get("key").asText() + ")" : "");
            CatalogEntry entry = entry(node, where, problems);
            if (entry != null) {
                if (!seen.add(entry.key())) {
                    problems.add(where + ": duplicate key");
                } else {
                    check(entry, where, problems);
                    entries.add(entry);
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Config catalog is invalid:\n - " + String.join("\n - ", problems));
        }
        return entries;
    }

    private CatalogEntry entry(JsonNode n, String where, List<String> problems) {
        String key = text(n, "key");
        String category = text(n, "category");
        String description = text(n, "description");
        if (key == null || category == null || description == null) {
            problems.add(where + ": key, category and description are required");
            return null;
        }
        ValueType type;
        Risk risk;
        try {
            type = ValueType.valueOf(String.valueOf(text(n, "valueType")));
        } catch (IllegalArgumentException e) {
            problems.add(where + ": valueType must be one of " + List.of(ValueType.values()));
            return null;
        }
        try {
            risk = Risk.valueOf(String.valueOf(text(n, "risk")));
        } catch (IllegalArgumentException e) {
            problems.add(where + ": risk must be LOW or HIGH");
            return null;
        }
        if (!n.has("defaultValue") || n.get("defaultValue").isNull()) {
            problems.add(where + ": defaultValue is required");
            return null;
        }
        JsonNode d = n.get("defaultValue");
        String def = d.isTextual() ? d.asText() : d.toString();
        List<String> enums = new ArrayList<>();
        if (n.has("enumValues") && n.get("enumValues").isArray()) {
            n.get("enumValues").forEach(e -> enums.add(e.asText()));
        }
        boolean overridable = n.has("cityOverridable") && n.get("cityOverridable").asBoolean(false);
        return new CatalogEntry(key, type, def, number(n, "min"), number(n, "max"), enums, text(n, "unit"), category,
                description, risk, overridable, text(n, "ownerService"),
                n.hasNonNull("wave") ? n.get("wave").asInt() : null, text(n, "consumerReadiness"),
                !n.has("seed") || n.get("seed").asBoolean(true), !n.has("active") || n.get("active").asBoolean(true));
    }

    private void check(CatalogEntry e, String where, List<String> problems) {
        if (!KEY.matcher(e.key()).matches()) {
            problems.add(where + ": key must be dotted camelCase words, e.g. dispatch.offerTtlSeconds");
        }
        if (e.valueType() == ValueType.ENUM && e.enumValues().isEmpty()) {
            problems.add(where + ": ENUM settings need enumValues");
        }
        if (e.min() != null && e.max() != null && new BigDecimal(e.min()).compareTo(new BigDecimal(e.max())) > 0) {
            problems.add(where + ": min is greater than max");
        }
        try {
            validator.validate(toDefinition(e), e.defaultValue());
        } catch (RuntimeException ex) {
            problems.add(where + ": defaultValue is not valid for its own definition (" + ex.getMessage() + ")");
        }
    }

    /** A transient definition carrying the catalog fields (the default is stored as given until normalised by the loader). */
    ConfigDefinition toDefinition(CatalogEntry e) {
        ConfigDefinition d = new ConfigDefinition();
        d.setSettingKey(e.key());
        d.setValueType(e.valueType());
        d.setDefaultValue(e.defaultValue());
        d.setMinValue(e.min());
        d.setMaxValue(e.max());
        d.setEnumValues(e.enumValues().isEmpty() ? null : String.join(",", e.enumValues()));
        d.setUnit(e.unit());
        d.setCategory(e.category());
        d.setDescription(e.description());
        d.setRisk(e.risk());
        d.setCityOverridable(e.cityOverridable());
        d.setOwnerService(e.ownerService());
        d.setWave(e.wave());
        d.setConsumerReadiness(e.consumerReadiness());
        d.setSeedDefault(e.seed());
        d.setActive(e.active());
        return d;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() || v.asText().isBlank() ? null : v.asText();
    }

    private static String number(JsonNode n, String field) {
        JsonNode v = n.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        return new BigDecimal(v.asText()).stripTrailingZeros().toPlainString();
    }
}
