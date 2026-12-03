package com.railcab.reports.execution.failure;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeoutException;

@Component
@Order(50)
public class TransientOperationFailureResolver implements ReportFailureResolver {

    @Override
    public boolean supports(Throwable root) {
        return root instanceof TimeoutException
                || root instanceof SocketTimeoutException
                || root instanceof ConnectException
                || root instanceof ResourceAccessException;
    }

    @Override
    public ReportFailureMapping resolve(Throwable root, String fallbackMessage, String fallbackCode) {
        return new ReportFailureMapping(fallbackMessage, fallbackCode, true);
    }
}
