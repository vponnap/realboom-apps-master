package com.railcab.reports.validation.spec.systemconfig;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;
import org.springframework.util.StringUtils;

import java.util.Optional;

public class ProviderTypeSpecification implements ValidationSpecification<String> {

    @Override
    public Optional<ValidationFailure> validate(String candidate) {
        if (!StringUtils.hasText(candidate)) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_PROVIDER_TYPE_EMPTY, "INVALID_PROVIDER_TYPE"));
        }
        return Optional.empty();
    }
}
