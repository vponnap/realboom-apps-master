package com.railcab.reports.validation.spec.request;

import java.time.LocalDate;
import java.util.Optional;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

public class ReportSpecDateRangeSpecification implements ValidationSpecification<ReportSpec> {

    @Override
    public Optional<ValidationFailure> validate(ReportSpec candidate) {
        if (candidate == null) {
            return Optional.empty();
        }
        Optional<ValidationFailure> manualFailure = validatePair("manualFromDate", "manualToDate",
                candidate.getManualFromDate(), candidate.getManualToDate());
        if (manualFailure.isPresent()) {
            return manualFailure;
        }
        Optional<ValidationFailure> customFailure = validatePair("customFromDate", "customToDate",
                candidate.getCustomFromDate(), candidate.getCustomToDate());
        if (customFailure.isPresent()) {
            return customFailure;
        }
        if (candidate.getSchedules() == null) {
            return Optional.empty();
        }
        for (int i = 0; i < candidate.getSchedules().size(); i++) {
            ReportScheduleConfig schedule = candidate.getSchedules().get(i);
            if (schedule == null) {
                continue;
            }
            Optional<ValidationFailure> scheduleFailure = validatePair(
                    "schedules[" + i + "].scheduledFromDate",
                    "schedules[" + i + "].scheduledToDate",
                    schedule.getScheduledFromDate(),
                    schedule.getScheduledToDate());
            if (scheduleFailure.isPresent()) {
                return scheduleFailure;
            }
        }
        return Optional.empty();
    }

    private Optional<ValidationFailure> validatePair(String fromName, String toName, LocalDate fromDate, LocalDate toDate) {
        if (fromDate == null && toDate == null) {
            return Optional.empty();
        }
        if (fromDate == null || toDate == null) {
            return failure(fromName + " and " + toName + " must be provided together");
        }
        if (fromDate.isAfter(toDate)) {
            return failure(fromName + " must be on or before " + toName);
        }
        return Optional.empty();
    }

    private Optional<ValidationFailure> failure(String message) {
        return Optional.of(new ValidationFailure(message, ReportsConstants.USER_CODE_GENERATION_ERROR));
    }
}
