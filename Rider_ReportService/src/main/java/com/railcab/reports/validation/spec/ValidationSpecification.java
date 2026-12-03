package com.railcab.reports.validation.spec;

import java.util.Optional;

public interface ValidationSpecification<T> {

    Optional<ValidationFailure> validate(T candidate);
}
