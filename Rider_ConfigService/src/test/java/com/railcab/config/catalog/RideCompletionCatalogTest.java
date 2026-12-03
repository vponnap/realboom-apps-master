package com.railcab.config.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.ConfigException;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;
import com.railcab.config.setting.ConfigValueValidator;
import com.railcab.config.setting.SearchRadiusValueValidator;
import com.railcab.config.setting.StringSettingValidator;

/**
 * The ride arrival/completion radius, early drop, trip sharing and support contact settings in the REAL catalog
 * (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md), and the catalog refusing a contact default in the wrong format.
 */
class RideCompletionCatalogTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final ConfigValueValidator validator =
            new ConfigValueValidator(MAPPER, new SearchRadiusValueValidator(), new StringSettingValidator());
    private final CatalogParser parser = new CatalogParser(MAPPER, validator);

    private Map<String, CatalogEntry> realCatalog() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/config-definitions.json")) {
            return parser.parse(in).stream().collect(Collectors.toMap(CatalogEntry::key, Function.identity()));
        }
    }

    @Test
    void theNewSettingsAreDefinedAsAgreed() throws Exception {
        Map<String, CatalogEntry> c = realCatalog();
        // key, type, default, min, max, risk, city overridable, owner
        Object[][] expected = {
                {"ride.arrival.radiusMeters", ValueType.INT, "500", "50", "5000", Risk.HIGH, true, "rider-ride"},
                {"ride.completion.radiusMeters", ValueType.INT, "500", "50", "5000", Risk.HIGH, true, "rider-ride"},
                {"ride.locationCheck.enforce", ValueType.BOOLEAN, "true", null, null, Risk.HIGH, true, "rider-ride"},
                {"ride.location.maxAgeSeconds", ValueType.INT, "60", "10", "600", Risk.LOW, true, "rider-ride"},
                {"ride.locationOverride.allowed", ValueType.BOOLEAN, "true", null, null, Risk.HIGH, true, "rider-ride"},
                {"ride.earlyDrop.confirmTimeoutSeconds", ValueType.INT, "180", "15", "600", Risk.LOW, true, "rider-ride"},
                {"ride.earlyDrop.voiceCallAfterSeconds", ValueType.INT, "45", "0", "600", Risk.LOW, true, "rider-ride"},
                {"ride.earlyDrop.timeoutAction", ValueType.ENUM, "ESCALATE", null, null, Risk.HIGH, true, "rider-ride"},
                {"ride.driverNearby.radiusMeters", ValueType.INT, "1000", "100", "5000", Risk.LOW, true, "rider-ride"},
                {"ride.waiting.freeMinutes", ValueType.INT, "3", "0", "30", Risk.HIGH, true, "rider-ride"},
                {"ride.share.baseUrl", ValueType.STRING, "", null, "300", Risk.LOW, false, "rider-ride"},
                {"ride.share.maxHours", ValueType.INT, "6", "1", "24", Risk.LOW, true, "rider-ride"},
                {"ride.share.endedGraceMinutes", ValueType.INT, "10", "0", "120", Risk.LOW, true, "rider-ride"},
                {"support.phone", ValueType.STRING, "", null, "16", Risk.LOW, false, "rider-config"},
                {"support.email", ValueType.STRING, "", null, "254", Risk.LOW, false, "rider-config"},
                {"support.whatsapp", ValueType.STRING, "", null, "16", Risk.LOW, false, "rider-config"},
        };
        for (Object[] row : expected) {
            CatalogEntry e = c.get((String) row[0]);
            assertThat(e).as((String) row[0]).isNotNull();
            assertThat(e.valueType()).as(e.key()).isEqualTo(row[1]);
            assertThat(e.defaultValue()).as(e.key()).isEqualTo(row[2]);
            assertThat(e.min()).as(e.key()).isEqualTo(row[3]);
            assertThat(e.max()).as(e.key()).isEqualTo(row[4]);
            assertThat(e.risk()).as(e.key()).isEqualTo(row[5]);
            assertThat(e.cityOverridable()).as(e.key()).isEqualTo(row[6]);
            assertThat(e.ownerService()).as(e.key()).isEqualTo(row[7]);
            assertThat(e.active()).as(e.key()).isTrue();
            assertThat(e.description()).as(e.key()).endsWith(".").hasSizeGreaterThan(30);
        }
        assertThat(c.get("ride.earlyDrop.timeoutAction").enumValues()).containsExactly("ACCEPT", "REJECT", "ESCALATE");
        // empty defaults are not seeded as stored rows (same as the other empty STRING settings)
        assertThat(c.get("ride.share.baseUrl").seed()).isFalse();
        assertThat(c.get("support.phone").seed()).isFalse();
    }

    @Test
    void aContactDefaultInTheWrongFormatStopsTheCatalog() {
        String bad = "{\"definitions\":[{\"key\":\"support.phone\",\"valueType\":\"STRING\",\"defaultValue\":\"98765 43210\","
                + "\"category\":\"C\",\"description\":\"d\",\"risk\":\"LOW\",\"ownerService\":\"rider-config\"}]}";

        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("support.phone")
                .hasMessageContaining("international format");
    }

    @Test
    void valuesAreCheckedAgainstTheRangesAndFormats() throws Exception {
        CatalogEntry radius = realCatalog().get("ride.completion.radiusMeters");
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(radius), "40")).isInstanceOf(ConfigException.class);
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(radius), "5001")).isInstanceOf(ConfigException.class);
        assertThat(validator.validate(parser.toDefinition(radius), "250")).isEqualTo("250");

        CatalogEntry action = realCatalog().get("ride.earlyDrop.timeoutAction");
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(action), "IGNORE")).isInstanceOf(ConfigException.class);
        assertThat(validator.validate(parser.toDefinition(action), "ESCALATE")).isEqualTo("ESCALATE");

        CatalogEntry freeMinutes = realCatalog().get("ride.waiting.freeMinutes");
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(freeMinutes), "31")).isInstanceOf(ConfigException.class);
        assertThat(validator.validate(parser.toDefinition(freeMinutes), "0")).isEqualTo("0");

        CatalogEntry nearby = realCatalog().get("ride.driverNearby.radiusMeters");
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(nearby), "99")).isInstanceOf(ConfigException.class);

        CatalogEntry email = realCatalog().get("support.email");
        assertThat(validator.validate(parser.toDefinition(email), "care@org-a.example")).isEqualTo("care@org-a.example");
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(email), "care")).isInstanceOf(ConfigException.class);

        CatalogEntry baseUrl = realCatalog().get("ride.share.baseUrl");
        assertThat(validator.validate(parser.toDefinition(baseUrl), "https://track.example.com")).isEqualTo("https://track.example.com");
        assertThatThrownBy(() -> validator.validate(parser.toDefinition(baseUrl), "track.example.com")).isInstanceOf(ConfigException.class);
    }
}
