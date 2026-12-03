package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.common.ConfigException;
import com.railcab.config.definition.model.ValueType;
import com.railcab.config.definition.persistence.ConfigDefinition;

/** Content rules of the radius JSON settings (section 7.3), on their own and through {@link ConfigValueValidator}. */
class SearchRadiusValueValidatorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final SearchRadiusValueValidator radius = new SearchRadiusValueValidator();
    private final ConfigValueValidator values = new ConfigValueValidator(MAPPER, radius, new StringSettingValidator());

    private static JsonNode json(String s) {
        try {
            return MAPPER.readTree(s);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void ok(String key, String value) {
        assertThatCode(() -> radius.validate(key, json(value))).doesNotThrowAnyException();
    }

    private void bad(String key, String value, String message) {
        assertThatThrownBy(() -> radius.validate(key, json(value))).isInstanceOf(ConfigException.class)
                .hasMessageContaining(message);
    }

    @Test
    void searchRadiiMustBeOneToSixAscendingStepsBetweenHalfAndFiftyKm() {
        String key = SearchRadiusConstants.SEARCH_RADII_KEY;
        ok(key, "[5.0,10.0,20.0]");
        ok(key, "[0.5]");
        ok(key, "[1,2,3,4,5,50]");
        bad(key, "[]", "1 to 6");
        bad(key, "[1,2,3,4,5,6,7]", "1 to 6");
        bad(key, "{\"a\":1}", "array");
        bad(key, "[1,\"2\"]", "must be numbers");
        bad(key, "[0.4,2]", "between 0.5 and 50");
        bad(key, "[2,51]", "between 0.5 and 50");
        bad(key, "[2,2]", "ascending");
        bad(key, "[6,4,2]", "ascending");
    }

    @Test
    void byVehicleTypeIsAnObjectOfVehicleTypeToSteps() {
        String key = SearchRadiusConstants.SEARCH_RADII_BY_VEHICLE_TYPE_KEY;
        ok(key, "{}");
        ok(key, "{\"BIKE\":[2,4,6],\"SUV\":[5,10,15],\"SEDAN_XL\":[3]}");
        bad(key, "[2,4,6]", "JSON object");
        bad(key, "{\"bike\":[2,4]}", "vehicle type codes");
        bad(key, "{\"BIKE\":[4,2]}", "(BIKE)");
        bad(key, "{\"AUTO\":5}", "array of 1 to 6");
    }

    @Test
    void otherKeysAreNotChecked() {
        ok("t.radii", "[9,1]");
        ok("driverEarnings.incentives", "\"anything\"");
    }

    @Test
    void theValueValidatorAppliesTheRulesOnSetAndKeepsTheCanonicalForm() {
        ConfigDefinition d = new ConfigDefinition();
        d.setSettingKey(SearchRadiusConstants.SEARCH_RADII_KEY);
        d.setValueType(ValueType.JSON);
        assertThat(values.validate(d, " [2, 4, 6] ")).isEqualTo("[2,4,6]");
        assertThatThrownBy(() -> values.validate(d, "[6,4]")).isInstanceOf(ConfigException.class)
                .hasMessageContaining("ascending");
        assertThatThrownBy(() -> values.validate(d, "[6,")).isInstanceOf(ConfigException.class)
                .hasMessageContaining("valid JSON");
    }
}
