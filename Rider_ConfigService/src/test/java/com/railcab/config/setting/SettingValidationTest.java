package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import com.railcab.config.common.ConfigException;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** Every value is validated against its definition: type, min/max, enum and the allowed scope (400 with a clear message). */
class SettingValidationTest extends ConfigIntegrationTest {

    @Autowired
    private SettingChangeService changes;
    @Autowired
    private SettingResolver resolver;

    private void assertRejected(String key, ScopeType scope, String city, String value, String messagePart) {
        assertThatThrownBy(() -> changes.set(key, scope, city, value, "test", null, ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getMessage()).contains(messagePart);
                });
    }

    @Test
    void integersMustBeWholeNumbersInsideTheRange() {
        assertRejected("t.lowInt", ScopeType.GLOBAL, null, "abc", "whole number");
        assertRejected("t.lowInt", ScopeType.GLOBAL, null, "1.5", "whole number");
        assertRejected("t.lowInt", ScopeType.GLOBAL, null, "0", "below the minimum");
        assertRejected("t.lowInt", ScopeType.GLOBAL, null, "101", "above the maximum");
        assertRejected("t.lowInt", ScopeType.GLOBAL, null, null, "required");
    }

    @Test
    void decimalsAreCheckedAndNormalised() {
        assertRejected("t.lowDecimal", ScopeType.GLOBAL, null, "five", "must be a number");
        assertRejected("t.lowDecimal", ScopeType.GLOBAL, null, "-0.1", "below the minimum");
        assertRejected("t.lowDecimal", ScopeType.GLOBAL, null, "5.01", "above the maximum");
        changes.set("t.lowDecimal", ScopeType.GLOBAL, null, "2.50", "ok", null, ADMIN);
        assertThat(resolver.resolveOne("t.lowDecimal", null).value()).isEqualTo("2.5");
    }

    @Test
    void booleansMustBeTrueOrFalse() {
        assertRejected("t.flag", ScopeType.GLOBAL, null, "yes", "true or false");
        changes.set("t.flag", ScopeType.GLOBAL, null, "FALSE", "off", null, ADMIN);
        assertThat(resolver.resolveOne("t.flag", null).value()).isEqualTo("false");
    }

    @Test
    void enumsMustBeOneOfTheAllowedValues() {
        assertRejected("t.mode", ScopeType.GLOBAL, null, "Z", "one of [A, B, C]");
        assertRejected("t.mode", ScopeType.GLOBAL, null, "a", "one of");
        changes.set("t.mode", ScopeType.GLOBAL, null, "B", "ok", null, ADMIN);
    }

    @Test
    void durationsCannotBeNegativeAndFollowTheirRange() {
        assertRejected("t.ttlSeconds", ScopeType.GLOBAL, null, "-1", "cannot be negative");
        assertRejected("t.ttlSeconds", ScopeType.GLOBAL, null, "4", "below the minimum");
        assertRejected("t.ttlSeconds", ScopeType.GLOBAL, null, "301", "above the maximum");
    }

    @Test
    void stringsAreBoundedByLengthAndJsonMustParse() {
        assertRejected("t.label", ScopeType.GLOBAL, null, "", "at least 1");
        assertRejected("t.label", ScopeType.GLOBAL, null, "this is far too long", "at most 10");
        assertRejected("t.radii", ScopeType.GLOBAL, null, "[1,", "valid JSON");
        assertRejected("t.radii", ScopeType.GLOBAL, null, "[1] [2]", "valid JSON");
        changes.set("t.radii", ScopeType.GLOBAL, null, "[ 5.0 , 10 ]", "ok", null, ADMIN);
        assertThat(resolver.resolveOne("t.radii", null).value()).isEqualTo("[5.0,10]");
    }

    @Test
    void theScopeMustBeAllowedForTheSetting() {
        assertRejected("t.flag", ScopeType.CITY, "BLR", "true", "cannot be overridden per city");
        assertRejected("t.lowInt", ScopeType.CITY, "NOWHERE", "5", "Unknown city");
        assertRejected("t.lowInt", ScopeType.CITY, null, "5", "cityCode is required");
        assertRejected("t.lowInt", ScopeType.CITY, "b l", "5", "cityCode must be");
        assertRejected("t.lowInt", ScopeType.GLOBAL, "BLR", "5", "must be empty");
        cities.deactivate("DEL", "admin");
        assertRejected("t.lowInt", ScopeType.CITY, "DEL", "5", "not active");
    }

    @Test
    void aReasonIsRequiredAndAnUnknownKeyIs404() {
        assertThatThrownBy(() -> changes.set("t.lowInt", ScopeType.GLOBAL, null, "5", "  ", null, ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("reason"));
        assertThatThrownBy(() -> changes.set("no.such", ScopeType.GLOBAL, null, "5", "r", null, ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void anUnchangedValueIsRejectedAndNothingIsWritten() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        assertRejected("t.lowInt", ScopeType.GLOBAL, null, "20", "unchanged");
        assertThat(jdbc.queryForObject("select count(*) from config_value_history", Integer.class)).isEqualTo(1);
    }
}
