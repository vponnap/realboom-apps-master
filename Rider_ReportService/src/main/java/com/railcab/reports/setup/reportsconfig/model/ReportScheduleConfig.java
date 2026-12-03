package com.railcab.reports.setup.reportsconfig.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.scheduling.support.CronExpression;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.CronScheduleType;
import com.railcab.reports.constants.EnumHelper.DayOfWeekEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.ReportsConstants;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class ReportScheduleConfig {

	@JsonPropertyDescription("Scheduling mechanism used to generate this schedule's cron expression.")
	private CronScheduleType cronScheduleType;

	@JsonPropertyDescription("Frequency for this schedule.")
	private ReportFrequencyEnum reportFrequency;

	@JsonPropertyDescription("Day of week applicable for weekly schedules.")
	private DayOfWeekEnum dayofWeek;

	@JsonPropertyDescription("Day of month applicable for monthly schedules.")
	private String dayOfMonth;

	@JsonPropertyDescription("Time of execution in HH:mm format.")
	private String time;

	@JsonPropertyDescription("Final cron expression for this schedule.")
	private String cronExpression;

	@JsonPropertyDescription("Timezone in which this schedule should be evaluated.")
	private String scheduleTimeZone;

	@JsonPropertyDescription("Scheduler execution data range start date for this schedule, inclusive.")
	private LocalDate scheduledFromDate;

	@JsonPropertyDescription("Scheduler execution data range end date for this schedule, inclusive.")
	private LocalDate scheduledToDate;

	@JsonPropertyDescription("Whether this schedule is active.")
	private Boolean active;

	public boolean isActiveSchedule() {
		return active == null || Boolean.TRUE.equals(active);
	}

	public boolean hasScheduledDateRange() {
		return scheduledFromDate != null && scheduledToDate != null;
	}

	public void ensureCron() {
		if (CronScheduleType.SCHEDULE_BUILDER.equals(cronScheduleType)) {
			buildCron();
		}
	}

	public void buildCron() {
		if (time == null || !time.contains(":")) {
			throw new IllegalArgumentException(ReportsConstants.ERR_TIME_FORMAT_INVALID);
		}
		if (reportFrequency == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY_TYPE);
		}
		String[] timeParts = time.split(":");
		String hour = timeParts[0];
		String minute = timeParts[1];
		switch (reportFrequency) {
		case DAILY:
			this.cronExpression = String.format("0 %s %s * * ?", minute, hour);
			break;
		case WEEKLY:
			if (dayofWeek == null) {
				throw new IllegalArgumentException(ReportsConstants.ERR_WEEKLY_DAY_REQUIRED);
			}
			this.cronExpression = String.format("0 %s %s ? * %s", minute, hour, dayofWeek.name());
			break;
		case MONTHLY:
			if (dayOfMonth == null) {
				throw new IllegalArgumentException(ReportsConstants.ERR_MONTHLY_DAY_REQUIRED);
			}
			this.cronExpression = String.format("0 %s %s %s * ?", minute, hour, Integer.parseInt(dayOfMonth));
			break;
		default:
			throw new IllegalArgumentException(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY_TYPE);
		}
	}

	public boolean shouldRunNow(LocalDateTime now) {
		if (!isActiveSchedule()) {
			return false;
		}
		ensureCron();
		if (cronExpression == null || cronExpression.isBlank()) {
			return false;
		}
		ZoneId zone = scheduleTimeZone != null && !scheduleTimeZone.isBlank()
				? ZoneId.of(scheduleTimeZone)
				: ZoneId.of(ReportsConstants.ZONE_ASIA_KOLKATA);
		CronExpression cron = CronExpression.parse(cronExpression);
		LocalDateTime previousMinute = now.minusMinutes(1);
		return cron.next(previousMinute.atZone(zone)).toLocalDateTime().withSecond(0).withNano(0)
				.equals(now.withSecond(0).withNano(0));
	}

	public void applyTo(ReportSpec spec) {
		spec.setCronScheduleType(cronScheduleType);
		spec.setReportFrequency(reportFrequency);
		spec.setSchedulerFrequency(reportFrequency);
		spec.setDayofWeek(dayofWeek);
		spec.setDayOfMonth(dayOfMonth);
		spec.setTime(time);
		spec.setCronExpression(cronExpression);
		if (scheduleTimeZone != null && !scheduleTimeZone.isBlank()) {
			spec.setScheduleTimeZone(scheduleTimeZone);
		}
		spec.setSchedules(List.of(this));
	}
}
