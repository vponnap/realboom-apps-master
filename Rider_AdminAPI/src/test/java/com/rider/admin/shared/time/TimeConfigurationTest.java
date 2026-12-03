package com.rider.admin.shared.time;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** railcab.time.* binding, validation and the Clock / zone beans. */
class TimeConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class,
                    ValidationAutoConfiguration.class))
            .withUserConfiguration(TimeConfiguration.class)
            .withBean(RailcabTimeProperties.class);

    @Test
    void defaultsAreKolkataForLegacyAndUtcForUam() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(TimeConstants.LEGACY_CLOCK_BEAN, Clock.class).getZone())
                    .isEqualTo(ZoneId.of("Asia/Kolkata"));
            assertThat(context.getBean(TimeConstants.UAM_SOURCE_ZONE_BEAN, ZoneId.class)).isEqualTo(ZoneId.of("UTC"));
        });
    }

    @Test
    void propertiesOverrideBothZonesIndependently() {
        runner.withPropertyValues("railcab.time.legacy-zone=America/New_York", "railcab.time.uam-source-zone=Asia/Kolkata")
                .run(context -> {
                    assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneId.of("America/New_York"));
                    assertThat(context.getBean(TimeConstants.UAM_SOURCE_ZONE_BEAN, ZoneId.class))
                            .isEqualTo(ZoneId.of("Asia/Kolkata"));
                });
    }

    @Test
    void uamSourceZonePropertyBinds() {
        runner.withPropertyValues("railcab.time.uam-source-zone=Europe/London")
                .run(context -> assertThat(context.getBean(TimeConstants.UAM_SOURCE_ZONE_BEAN, ZoneId.class))
                        .isEqualTo(ZoneId.of("Europe/London")));
    }

    @Test
    void unknownZoneFailsTheStartupNamingTheProperty() {
        runner.withPropertyValues("railcab.time.legacy-zone=Mars/Olympus").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("railcab.time.legacy-zone");
        });
        runner.withPropertyValues("railcab.time.uam-source-zone=IST").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("railcab.time.uam-source-zone");
        });
    }

    @Test
    void blankZoneFailsValidation() {
        runner.withPropertyValues("railcab.time.legacy-zone=").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void legacyClockGivesTheBusinessDayNotTheUtcDay() {
        Clock ist = Clock.fixed(Instant.parse("2026-10-19T20:00:00Z"), ZoneId.of("Asia/Kolkata"));
        assertThat(java.time.LocalDate.now(ist)).hasToString("2026-10-20");
        assertThat(java.time.LocalDate.now(Clock.fixed(Instant.parse("2026-10-19T20:00:00Z"), ZoneId.of("UTC"))))
                .hasToString("2026-10-19");
    }

    @Test
    void resolveRejectsNull() {
        assertThatThrownBy(() -> TimeConfiguration.resolve(null, "railcab.time.legacy-zone"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("railcab.time.legacy-zone");
    }
}
