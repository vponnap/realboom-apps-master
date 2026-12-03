package com.railcab.reports.execution.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ReportExecutionLimiterTest {

    private static ReportExecutionLimiter limiter(int global, int perKey) {
        ReportExecutionLimiter limiter = new ReportExecutionLimiter();
        ReflectionTestUtils.setField(limiter, "maxConcurrency", global);
        ReflectionTestUtils.setField(limiter, "perKeyMaxConcurrency", perKey);
        ReflectionTestUtils.setField(limiter, "acquireTimeoutMs", 10L);
        ReflectionTestUtils.invokeMethod(limiter, "init");
        return limiter;
    }

    @Test
    void aSecondRunOfTheSameReportIsRefusedAndTheGlobalPermitIsReturned() throws Exception {
        ReportExecutionLimiter limiter = limiter(2, 1);

        assertThat(limiter.tryAcquire("P", "R")).isTrue();
        assertThat(limiter.availableGlobalPermits()).isEqualTo(1);
        assertThat(limiter.tryAcquire("P", "R")).isFalse();
        assertThat(limiter.availableGlobalPermits()).isEqualTo(1);

        limiter.release("P", "R");
        assertThat(limiter.availableGlobalPermits()).isEqualTo(2);
        assertThat(limiter.tryAcquire("P", "R")).isTrue();
    }

    @Test
    void differentReportsShareOnlyTheGlobalLimit() throws Exception {
        ReportExecutionLimiter limiter = limiter(2, 1);

        assertThat(limiter.tryAcquire("P", "A")).isTrue();
        assertThat(limiter.tryAcquire("P", "B")).isTrue();
        assertThat(limiter.tryAcquire("P", "C")).isFalse();
        assertThat(limiter.tryAcquire(null, null)).isFalse();
    }

    @Test
    void nullProductAndReportCodesShareOneAnonymousKey() throws Exception {
        ReportExecutionLimiter limiter = limiter(2, 1);
        assertThat(limiter.tryAcquire(null, null)).isTrue();
        assertThat(limiter.tryAcquire(null, null)).isFalse();
        limiter.release(null, null);
        assertThat(limiter.availableGlobalPermits()).isEqualTo(2);
    }
}
