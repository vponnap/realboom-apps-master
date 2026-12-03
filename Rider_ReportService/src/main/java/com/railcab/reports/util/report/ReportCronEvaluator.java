package com.railcab.reports.util.report;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;

import lombok.extern.slf4j.Slf4j;

/**
 * Evaluates cron expressions to decide if a report should run.
 */
@Component
@Slf4j
public class ReportCronEvaluator {

    /**
     * Evaluates whether a report should run within the execution window.
     */
    public boolean shouldExecute(String cronExpr, LocalDateTime now, Instant lastExecutedAt) {
        log.info(ReportsConstants.LOG_CRON_EVALUATE, cronExpr, now, lastExecutedAt);
        try {
            if (cronExpr == null || cronExpr.isEmpty()) {
                log.warn(ReportsConstants.LOG_CRON_EMPTY);
                return false;
            }
            CronExpression cron = CronExpression.parse(cronExpr);
            LocalDateTime windowStart = now.minusMinutes(30);
            LocalDateTime nextExec = cron.next(windowStart);
            log.debug(ReportsConstants.LOG_CRON_NEXT_EXEC, nextExec, windowStart);
            if (nextExec == null) {
                log.warn(ReportsConstants.LOG_CRON_NEXT_NULL);
                return false;
            }
            if (nextExec.isAfter(now)) {
                log.info(ReportsConstants.LOG_CRON_NEXT_AFTER_NOW, nextExec, now);
                return false;
            }
            LocalDateTime lastExecLdt = lastExecutedAt != null
                    ? LocalDateTime.ofInstant(lastExecutedAt, ZoneId.systemDefault())
                    : null;
            if (lastExecLdt != null && !lastExecLdt.isBefore(nextExec)) {
                log.info(ReportsConstants.LOG_CRON_ALREADY_EXECUTED, lastExecLdt, nextExec);
                return false;
            }
            log.info(ReportsConstants.LOG_CRON_EXECUTION_ALLOWED, nextExec, lastExecutedAt);
            return true;
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_CRON_EVALUATE_ERROR, cronExpr, e.getMessage(), e);
            throw e;
        }
    }
}

