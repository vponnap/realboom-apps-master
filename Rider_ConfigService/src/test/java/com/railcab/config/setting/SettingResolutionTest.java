package com.railcab.config.setting;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.railcab.config.setting.SettingResolver.ResolvedValue;
import com.railcab.config.setting.SettingResolver.Source;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.ConfigIntegrationTest;

/** Resolution order: CITY row, else GLOBAL row, else catalog default; only ACTIVE values count. */
class SettingResolutionTest extends ConfigIntegrationTest {

    @Autowired
    private SettingResolver resolver;
    @Autowired
    private SettingChangeService changes;

    @Test
    void withoutAnyValueTheCatalogDefaultIsUsed() {
        ResolvedValue v = resolver.resolveOne("t.lowInt", null);
        assertThat(v.value()).isEqualTo("10");
        assertThat(v.source()).isEqualTo(Source.DEFAULT);
        assertThat(v.version()).isZero();
    }

    @Test
    void aGlobalValueBeatsTheDefaultForEveryCity() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "tune", null, ADMIN);

        assertThat(resolver.resolveOne("t.lowInt", null)).extracting(ResolvedValue::value, ResolvedValue::source)
                .containsExactly("20", Source.GLOBAL);
        assertThat(resolver.resolveOne("t.lowInt", "BLR")).extracting(ResolvedValue::value, ResolvedValue::source)
                .containsExactly("20", Source.GLOBAL);
    }

    @Test
    void aCityOverrideBeatsGlobalOnlyForThatCity() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "tune", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "blr", "35", "bengaluru is busier", null, ADMIN);

        ResolvedValue blr = resolver.resolveOne("t.lowInt", "BLR");
        assertThat(blr.value()).isEqualTo("35");
        assertThat(blr.source()).isEqualTo(Source.CITY);
        assertThat(resolver.resolveOne("t.lowInt", "blr").value()).isEqualTo("35");
        assertThat(resolver.resolveOne("t.lowInt", "DEL")).extracting(ResolvedValue::value, ResolvedValue::source)
                .containsExactly("20", Source.GLOBAL);
        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("20");
    }

    @Test
    void anUnknownCityFallsBackToGlobalInsteadOfFailing() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "tune", null, ADMIN);
        assertThat(resolver.resolveOne("t.lowInt", "NOWHERE").value()).isEqualTo("20");
    }

    @Test
    void aCityRowIsIgnoredWhenTheSettingIsNotCityOverridable() {
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "35", "x", null, ADMIN);
        // The catalog later says the setting is global-only: simulate by editing the stored definition.
        jdbc.update("update config_definition set city_overridable = false where setting_key = 't.lowInt'");

        assertThat(resolver.resolveOne("t.lowInt", "BLR")).extracting(ResolvedValue::value, ResolvedValue::source)
                .containsExactly("10", Source.DEFAULT);
    }

    @Test
    void scheduledValuesHaveNoEffectUntilTheyAreActivated() {
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "now", null, ADMIN);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "99", "next week", clock.instant().plus(Duration.ofDays(7)), ADMIN);
        changes.set("t.lowDecimal", ScopeType.CITY, "BLR", "2.5", "later", clock.instant().plus(Duration.ofDays(1)), ADMIN);

        assertThat(resolver.resolveOne("t.lowInt", null).value()).isEqualTo("20");
        assertThat(resolver.resolveOne("t.lowDecimal", "BLR")).extracting(ResolvedValue::value, ResolvedValue::source)
                .containsExactly("1.5", Source.DEFAULT);
    }

    @Test
    void resolvingAllKeysAndReportingUnknownOnes() {
        var all = resolver.resolve("BLR", null);
        assertThat(all.values()).containsKeys("t.lowInt", "t.highInt", "t.flag", "t.radii");
        assertThat(all.values().get("t.radii").value()).isEqualTo("[1,2]");

        var some = resolver.resolve(null, List.of("t.flag", "no.such"));
        assertThat(some.values()).containsOnlyKeys("t.flag");
        assertThat(some.unknownKeys()).containsExactly("no.such");
    }

    @Test
    void theResolveVersionIsTheGlobalCounter() {
        assertThat(resolver.resolve(null, List.of("t.lowInt")).version()).isZero();
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "21", "b", null, ADMIN);
        var r = resolver.resolve(null, List.of("t.lowInt"));
        assertThat(r.version()).isEqualTo(2);
        assertThat(r.values().get("t.lowInt").version()).isEqualTo(2);
    }
}
