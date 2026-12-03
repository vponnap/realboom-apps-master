package com.railcab.reports.validation.spec.systemconfig;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class MailConfigPresentSpecification implements ValidationSpecification<MailConfig> {

    @Override
    public Optional<ValidationFailure> validate(MailConfig candidate) {
        if (candidate == null) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_MAIL_CONFIG_NULL, "INVALID_MAIL_CONFIG"));
        }
        if (candidate.getProvider() == null) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_MAIL_PROVIDER_REQUIRED, "INVALID_MAIL_CONFIG"));
        }
        return Optional.empty();
    }
}
