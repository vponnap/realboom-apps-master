package com.railcab.reports.validation.spec.archival;

import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class ArchivalCorrectionFieldsSpecification implements ValidationSpecification<ArchivalCorrectionRequest> {

    @Override
    public Optional<ValidationFailure> validate(ArchivalCorrectionRequest candidate) {
        if (candidate == null || candidate.getCorrectedFields() == null || candidate.getCorrectedFields().isEmpty()) {
            return Optional.of(new ValidationFailure("correctedFields is required", "INVALID_ARCHIVAL_CORRECTION_FIELDS"));
        }
        if (candidate.getCorrectedFields().containsKey("_id") || candidate.getCorrectedFields().containsKey("id")) {
            return Optional.of(new ValidationFailure("_id/id cannot be corrected", "INVALID_ARCHIVAL_CORRECTION_FIELDS"));
        }
        return Optional.empty();
    }
}
