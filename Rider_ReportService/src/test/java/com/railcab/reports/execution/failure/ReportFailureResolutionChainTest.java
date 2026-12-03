package com.railcab.reports.execution.failure;

import com.railcab.reports.constants.ReportsConstants;
import org.junit.jupiter.api.Test;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportFailureResolutionChainTest {

    @Test
    void shouldResolveAesMissingWithSpecificCode() {
        ReportFailureResolutionChain chain = new ReportFailureResolutionChain(List.of(
                new AesMissingFailureResolver(),
                new ProviderTransientFailureResolver(),
                new TenantScopedTransientFailureResolver(),
                new TransientOperationFailureResolver(),
                new DefaultFailureResolver()
        ));

        ReportFailureMapping mapping = chain.resolve(
                new IllegalStateException(ReportsConstants.ERR_AES_KEY_MISSING),
                ReportsConstants.USER_MSG_GENERATION_ERROR,
                ReportsConstants.USER_CODE_GENERATION_ERROR
        );

        assertEquals(ReportsConstants.USER_CODE_AES_MISSING, mapping.userCode());
        assertEquals(ReportsConstants.USER_MSG_AES_MISSING, mapping.userMessage());
        assertFalse(mapping.retryable());
    }

    @Test
    void shouldResolveTransientFailureAsRetryable() {
        ReportFailureResolutionChain chain = new ReportFailureResolutionChain(List.of(
                new AesMissingFailureResolver(),
                new ProviderTransientFailureResolver(),
                new TenantScopedTransientFailureResolver(),
                new TransientOperationFailureResolver(),
                new DefaultFailureResolver()
        ));

        ReportFailureMapping mapping = chain.resolve(
                new SocketTimeoutException("timeout"),
                ReportsConstants.USER_MSG_DELIVERY_ERROR,
                ReportsConstants.USER_CODE_DELIVERY_ERROR
        );

        assertEquals(ReportsConstants.USER_CODE_DELIVERY_ERROR, mapping.userCode());
        assertEquals(ReportsConstants.USER_MSG_DELIVERY_ERROR, mapping.userMessage());
        assertTrue(mapping.retryable());
    }

    @Test
    void shouldResolveProviderTransientFailureAsRetryable() {
        ReportFailureResolutionChain chain = new ReportFailureResolutionChain(List.of(
                new AesMissingFailureResolver(),
                new ProviderTransientFailureResolver(),
                new TenantScopedTransientFailureResolver(),
                new TransientOperationFailureResolver(),
                new DefaultFailureResolver()
        ));

        ReportFailureMapping mapping = chain.resolve(
                new RuntimeException("S3 connection timed out"),
                ReportsConstants.USER_MSG_DELIVERY_ERROR,
                ReportsConstants.USER_CODE_DELIVERY_ERROR
        );

        assertTrue(mapping.retryable());
    }

    @Test
    void shouldResolveTenantScopedTransientFailureAsRetryable() {
        ReportFailureResolutionChain chain = new ReportFailureResolutionChain(List.of(
                new AesMissingFailureResolver(),
                new ProviderTransientFailureResolver(),
                new TenantScopedTransientFailureResolver(),
                new TransientOperationFailureResolver(),
                new DefaultFailureResolver()
        ));

        ReportFailureMapping mapping = chain.resolve(
                new RuntimeException("Tenant T1 temporarily unavailable due to throttling"),
                ReportsConstants.USER_MSG_GENERATION_ERROR,
                ReportsConstants.USER_CODE_GENERATION_ERROR
        );

        assertTrue(mapping.retryable());
    }
}
