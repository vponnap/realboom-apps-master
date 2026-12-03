package com.railcab.reports.validation.spec.request;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class ReportsMetadataIdSpecification implements ValidationSpecification<ReportsMetadata> {

    @Override
    public Optional<ValidationFailure> validate(ReportsMetadata candidate) {
        if (candidate == null || candidate.getId() == null || candidate.getId().isBlank()) {
            return Optional.of(new ValidationFailure(ReportsConstants.JOB_LOG_ID_REQUIRED,
                    ReportsConstants.USER_CODE_GENERATION_ERROR));
        }
        return Optional.empty();
    }
}
