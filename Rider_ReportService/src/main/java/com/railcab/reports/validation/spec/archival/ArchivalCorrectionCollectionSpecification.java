package com.railcab.reports.validation.spec.archival;

import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class ArchivalCorrectionCollectionSpecification implements ValidationSpecification<ArchivalCorrectionRequest> {

    @Override
    public Optional<ValidationFailure> validate(ArchivalCorrectionRequest candidate) {
        if (candidate == null || candidate.getCollectionName() == null || candidate.getCollectionName().isBlank()) {
            return Optional.of(new ValidationFailure("collectionName is required", "INVALID_ARCHIVAL_COLLECTION"));
        }
        return Optional.empty();
    }
}
