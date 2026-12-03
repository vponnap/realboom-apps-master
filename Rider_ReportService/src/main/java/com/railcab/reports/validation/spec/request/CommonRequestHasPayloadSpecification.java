package com.railcab.reports.validation.spec.request;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class CommonRequestHasPayloadSpecification implements ValidationSpecification<CommonRequestObject> {

    @Override
    public Optional<ValidationFailure> validate(CommonRequestObject candidate) {
        if (candidate == null || candidate.getRequestObject() == null) {
            return Optional.of(new ValidationFailure(ReportsConstants.INVALID_REQUEST_MSG,
                    ReportsConstants.USER_CODE_GENERATION_ERROR));
        }
        return Optional.empty();
    }
}
