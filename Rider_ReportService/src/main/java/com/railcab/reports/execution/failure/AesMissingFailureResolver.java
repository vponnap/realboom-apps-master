package com.railcab.reports.execution.failure;

import com.railcab.reports.constants.ReportsConstants;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
public class AesMissingFailureResolver implements ReportFailureResolver {

    @Override
    public boolean supports(Throwable root) {
        return root instanceof IllegalStateException
                && ReportsConstants.ERR_AES_KEY_MISSING.equals(root.getMessage());
    }

    @Override
    public ReportFailureMapping resolve(Throwable root, String fallbackMessage, String fallbackCode) {
        return new ReportFailureMapping(ReportsConstants.USER_MSG_AES_MISSING, ReportsConstants.USER_CODE_AES_MISSING);
    }
}
