package com.railcab.reports.validation.spec.request;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class ReportSpecOutputFileNameSpecification implements ValidationSpecification<ReportSpec> {

    @Override
    public Optional<ValidationFailure> validate(ReportSpec candidate) {
        if (candidate == null || candidate.getOutputFileName() == null || candidate.getOutputFileName().isBlank()) {
            return Optional.of(new ValidationFailure(ReportsConstants.INVALID_REQUEST_MSG,
                    ReportsConstants.USER_CODE_GENERATION_ERROR));
        }
        return Optional.empty();
    }
}
