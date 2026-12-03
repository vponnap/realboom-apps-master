package com.railcab.reports.validation.spec.systemconfig;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;
import org.springframework.util.StringUtils;

import java.util.Optional;

public class SmtpMailConfigRequiredFieldsSpecification implements ValidationSpecification<MailConfig> {

    @Override
    public Optional<ValidationFailure> validate(MailConfig candidate) {
        if (candidate == null) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_SMTP_CONFIG_NULL, "INVALID_SMTP_CONFIG"));
        }
        if (!StringUtils.hasText(candidate.getHost())
                || candidate.getPort() <= 0
                || !StringUtils.hasText(candidate.getUsername())
                || !StringUtils.hasText(candidate.getPassword())
                || !StringUtils.hasText(candidate.getFromEmail())) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_INVALID_SMTP_CONFIG, "INVALID_SMTP_CONFIG"));
        }
        return Optional.empty();
    }
}
