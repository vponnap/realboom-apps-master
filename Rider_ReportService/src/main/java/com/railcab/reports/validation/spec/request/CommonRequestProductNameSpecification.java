package com.railcab.reports.validation.spec.request;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class CommonRequestProductNameSpecification implements ValidationSpecification<CommonRequestObject> {

    @Override
    public Optional<ValidationFailure> validate(CommonRequestObject candidate) {
        if (candidate == null || candidate.getProductName() == null || candidate.getProductName().isBlank()) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_PRODUCT_NAME_EMPTY,
                    ReportsConstants.USER_CODE_GENERATION_ERROR));
        }
        return Optional.empty();
    }
}
