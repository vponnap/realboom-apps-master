package com.railcab.reports.validation.spec;

import java.util.List;
import java.util.Optional;

public class CompositeValidationSpecification<T> implements ValidationSpecification<T> {

    private final List<ValidationSpecification<T>> specifications;

    public CompositeValidationSpecification(List<ValidationSpecification<T>> specifications) {
        this.specifications = specifications;
    }

    @Override
    public Optional<ValidationFailure> validate(T candidate) {
        for (ValidationSpecification<T> specification : specifications) {
            Optional<ValidationFailure> failure = specification.validate(candidate);
            if (failure.isPresent()) {
                return failure;
            }
        }
        return Optional.empty();
    }
}
