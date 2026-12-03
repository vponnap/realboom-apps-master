package com.railcab.reports.execution.failure;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(40)
public class ProviderTransientFailureResolver implements ReportFailureResolver {

    @Override
    public boolean supports(Throwable root) {
        if (root == null) {
            return false;
        }
        String type = root.getClass().getName().toLowerCase();
        String message = root.getMessage() == null ? "" : root.getMessage().toLowerCase();

        boolean providerScoped = type.contains("sdkclientexception")
                || type.contains("jsch")
                || type.contains("mail")
                || message.contains("s3")
                || message.contains("sftp")
                || message.contains("smtp")
                || message.contains("mailgun");

        boolean transientSignal = type.contains("timeout")
                || type.contains("connect")
                || type.contains("resourceaccessexception")
                || message.contains("timed out")
                || message.contains("connection reset")
                || message.contains("temporarily unavailable");

        return providerScoped && transientSignal;
    }

    @Override
    public ReportFailureMapping resolve(Throwable root, String fallbackMessage, String fallbackCode) {
        return new ReportFailureMapping(fallbackMessage, fallbackCode, true);
    }
}
