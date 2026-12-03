package com.railcab.reports.validation.spec.archival;

import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class ArchivalCorrectionIdSpecification implements ValidationSpecification<ArchivalCorrectionRequest> {

    @Override
    public Optional<ValidationFailure> validate(ArchivalCorrectionRequest candidate) {
        if (candidate == null || candidate.getId() == null || candidate.getId().isBlank()) {
            return Optional.of(new ValidationFailure("id is required", "INVALID_ARCHIVAL_DOCUMENT_ID"));
        }
        return Optional.empty();
    }
}
