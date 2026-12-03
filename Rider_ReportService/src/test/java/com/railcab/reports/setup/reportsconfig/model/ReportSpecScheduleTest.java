package com.railcab.reports.setup.reportsconfig.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.CronScheduleType;
import com.railcab.reports.constants.EnumHelper.DayOfWeekEnum;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;

class ReportSpecScheduleTest {

    private static ReportScheduleConfig schedule(ReportFrequencyEnum frequency, String time) {
        ReportScheduleConfig s = new ReportScheduleConfig();
        s.setCronScheduleType(CronScheduleType.SCHEDULE_BUILDER);
        s.setReportFrequency(frequency);
        s.setTime(time);
        return s;
    }

    private static ReportSpec spec(ReportFrequencyEnum frequency, String time) {
        ReportSpec s = new ReportSpec();
        s.setCronScheduleType(CronScheduleType.SCHEDULE_BUILDER);
        s.setReportFrequency(frequency);
        s.setTime(time);
        s.setOutputFileName("daily");
        return s;
    }

    @Test
    void scheduleBuildsDailyWeeklyAndMonthlyCronExpressions() {
        ReportScheduleConfig daily = schedule(ReportFrequencyEnum.DAILY, "07:30");
        daily.ensureCron();
        assertThat(daily.getCronExpression()).isEqualTo("0 30 07 * * ?");

        ReportScheduleConfig weekly = schedule(ReportFrequencyEnum.WEEKLY, "18:05");
        weekly.setDayofWeek(DayOfWeekEnum.FRI);
        weekly.ensureCron();
        assertThat(weekly.getCronExpression()).isEqualTo("0 05 18 ? * FRI");

        ReportScheduleConfig monthly = schedule(ReportFrequencyEnum.MONTHLY, "00:00");
        monthly.setDayOfMonth("05");
        monthly.ensureCron();
        assertThat(monthly.getCronExpression()).isEqualTo("0 00 00 5 * ?");
    }

    @Test
    void scheduleRejectsIncompleteDefinitions() {
        assertThatThrownBy(() -> schedule(ReportFrequencyEnum.DAILY, null).buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule(ReportFrequencyEnum.DAILY, "0730").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule(null, "07:30").buildCron()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule(ReportFrequencyEnum.WEEKLY, "07:30").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule(ReportFrequencyEnum.MONTHLY, "07:30").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> schedule(ReportFrequencyEnum.CUSTOM, "07:30").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ensureCronOnlyBuildsForTheScheduleBuilderType() {
        ReportScheduleConfig manual = new ReportScheduleConfig();
        manual.setCronScheduleType(CronScheduleType.CRON_EXPRESSION);
        manual.setCronExpression("0 0 1 * * ?");
        manual.ensureCron();
        assertThat(manual.getCronExpression()).isEqualTo("0 0 1 * * ?");
    }

    @Test
    void scheduleActivityAndDateRange() {
        ReportScheduleConfig s = new ReportScheduleConfig();
        assertThat(s.isActiveSchedule()).isTrue();
        s.setActive(false);
        assertThat(s.isActiveSchedule()).isFalse();
        s.setActive(true);
        assertThat(s.isActiveSchedule()).isTrue();

        assertThat(s.hasScheduledDateRange()).isFalse();
        s.setScheduledFromDate(LocalDate.of(2026, 1, 1));
        assertThat(s.hasScheduledDateRange()).isFalse();
        s.setScheduledToDate(LocalDate.of(2026, 1, 31));
        assertThat(s.hasScheduledDateRange()).isTrue();
    }

    @Test
    void scheduleShouldRunNowOnlyAtTheScheduledMinuteInItsTimeZone() {
        ReportScheduleConfig s = schedule(ReportFrequencyEnum.DAILY, "07:30");
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30, 15))).isTrue();
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 31))).isFalse();

        s.setScheduleTimeZone("UTC");
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isTrue();

        s.setActive(false);
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isFalse();

        ReportScheduleConfig noCron = new ReportScheduleConfig();
        noCron.setCronScheduleType(CronScheduleType.CRON_EXPRESSION);
        assertThat(noCron.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isFalse();
    }

    @Test
    void scheduleAppliesItselfToASpec() {
        ReportScheduleConfig s = schedule(ReportFrequencyEnum.WEEKLY, "09:00");
        s.setDayofWeek(DayOfWeekEnum.MON);
        s.setScheduleTimeZone("Europe/Paris");
        s.ensureCron();
        ReportSpec spec = new ReportSpec();

        s.applyTo(spec);

        assertThat(spec.getCronExpression()).isEqualTo(s.getCronExpression());
        assertThat(spec.getSchedulerFrequency()).isEqualTo(ReportFrequencyEnum.WEEKLY);
        assertThat(spec.getDayofWeek()).isEqualTo(DayOfWeekEnum.MON);
        assertThat(spec.getScheduleTimeZone()).isEqualTo("Europe/Paris");
        assertThat(spec.getSchedules()).containsExactly(s);

        ReportScheduleConfig noZone = schedule(ReportFrequencyEnum.DAILY, "09:00");
        ReportSpec other = new ReportSpec();
        other.setScheduleTimeZone("Asia/Tokyo");
        noZone.applyTo(other);
        assertThat(other.getScheduleTimeZone()).isEqualTo("Asia/Tokyo");
    }

    @Test
    void specBuildsItsOwnCronAndRejectsInvalidInput() {
        ReportSpec daily = spec(ReportFrequencyEnum.DAILY, "06:15");
        daily.ensureCron();
        assertThat(daily.getCronExpression()).isEqualTo("0 15 06 * * ?");

        ReportSpec weekly = spec(ReportFrequencyEnum.WEEKLY, "06:15");
        weekly.setDayofWeek(DayOfWeekEnum.SUN);
        weekly.buildCron();
        assertThat(weekly.getCronExpression()).isEqualTo("0 15 06 ? * SUN");

        ReportSpec monthly = spec(ReportFrequencyEnum.MONTHLY, "06:15");
        monthly.setDayOfMonth("28");
        monthly.buildCron();
        assertThat(monthly.getCronExpression()).isEqualTo("0 15 06 28 * ?");

        assertThatThrownBy(() -> spec(ReportFrequencyEnum.DAILY, null).buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> spec(ReportFrequencyEnum.WEEKLY, "06:15").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> spec(ReportFrequencyEnum.MONTHLY, "06:15").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> spec(ReportFrequencyEnum.CUSTOM, "06:15").buildCron())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ensureCronSkipsWhenNoTypeOrAnExplicitCronIsConfiguredAndBuildsActiveSchedules() {
        ReportSpec noType = new ReportSpec();
        noType.ensureCron();
        noType.buildCron();
        assertThat(noType.getCronExpression()).isNull();

        ReportSpec explicit = new ReportSpec();
        explicit.setCronScheduleType(CronScheduleType.CRON_EXPRESSION);
        explicit.setCronExpression("0 0 2 * * ?");
        ReportScheduleConfig active = schedule(ReportFrequencyEnum.DAILY, "03:00");
        ReportScheduleConfig inactive = schedule(ReportFrequencyEnum.DAILY, "bad");
        inactive.setActive(false);
        explicit.setSchedules(new ArrayList<>(List.of(active, inactive)));
        explicit.ensureCron();
        assertThat(explicit.getCronExpression()).isEqualTo("0 0 2 * * ?");
        assertThat(active.getCronExpression()).isEqualTo("0 00 03 * * ?");
        assertThat(inactive.getCronExpression()).isNull();
    }

    @Test
    void executionModesAreOptIn() {
        ReportSpec s = new ReportSpec();
        assertThat(s.supportsExecutionMode(ReportExecutionMode.MANUAL)).isTrue();
        s.setSupportedExecutionModes(List.of());
        assertThat(s.supportsExecutionMode(ReportExecutionMode.MANUAL)).isTrue();
        s.setSupportedExecutionModes(List.of(ReportExecutionMode.SCHEDULER));
        assertThat(s.supportsExecutionMode(ReportExecutionMode.MANUAL)).isFalse();
        assertThat(s.supportsExecutionMode(ReportExecutionMode.SCHEDULER)).isTrue();
        assertThat(s.supportsExecutionMode(null)).isTrue();
    }

    @Test
    void executionDateRangePrefersCustomThenManualThenAScheduledRange() {
        ReportSpec s = new ReportSpec();
        assertThat(s.hasExecutionDateRange()).isFalse();
        assertThat(s.getExecutionFromDate()).isNull();
        assertThat(s.getExecutionToDate()).isNull();

        ReportScheduleConfig dated = schedule(ReportFrequencyEnum.DAILY, "01:00");
        dated.setScheduledFromDate(LocalDate.of(2026, 3, 1));
        dated.setScheduledToDate(LocalDate.of(2026, 3, 5));
        ReportScheduleConfig inactiveDated = schedule(ReportFrequencyEnum.DAILY, "01:00");
        inactiveDated.setActive(false);
        inactiveDated.setScheduledFromDate(LocalDate.of(2020, 1, 1));
        inactiveDated.setScheduledToDate(LocalDate.of(2020, 1, 2));
        s.setSchedules(List.of(inactiveDated, schedule(ReportFrequencyEnum.DAILY, "02:00"), dated));
        assertThat(s.hasScheduledDateRange()).isTrue();
        assertThat(s.getExecutionFromDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(s.getExecutionToDate()).isEqualTo(LocalDate.of(2026, 3, 5));

        s.setManualFromDate(LocalDate.of(2026, 4, 1));
        s.setManualToDate(LocalDate.of(2026, 4, 2));
        assertThat(s.hasManualDateRange()).isTrue();
        assertThat(s.getExecutionFromDate()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(s.getExecutionToDate()).isEqualTo(LocalDate.of(2026, 4, 2));

        s.setCustomFromDate(LocalDate.of(2026, 5, 1));
        s.setCustomToDate(LocalDate.of(2026, 5, 9));
        assertThat(s.hasCustomDateRange()).isTrue();
        assertThat(s.getExecutionFromDate()).isEqualTo(LocalDate.of(2026, 5, 1));
        assertThat(s.getExecutionToDate()).isEqualTo(LocalDate.of(2026, 5, 9));

        s.clearExecutionDateRanges();
        assertThat(s.hasCustomDateRange()).isFalse();
        assertThat(s.hasManualDateRange()).isFalse();
        assertThat(s.hasExecutionDateRange()).isTrue();

        s.setSchedules(List.of());
        assertThat(s.hasExecutionDateRange()).isFalse();
    }

    @Test
    void specShouldRunNowUsesItsCronAndTimeZone() {
        ReportSpec s = new ReportSpec();
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isFalse();
        s.setCronExpression(" ");
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isFalse();

        s.setCronExpression("0 30 07 * * ?");
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isTrue();
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 8, 30))).isFalse();
        s.setScheduleTimeZone("UTC");
        assertThat(s.shouldRunNow(LocalDateTime.of(2026, 3, 2, 7, 30))).isTrue();
    }
}
