package com.railcab.franchise.adapter.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.DemandAlertService;
import com.railcab.franchise.config.DemandAlertProperties;

/** The job runs the alert only while it is switched on, and a failed run never escapes the scheduler. */
class DemandAlertJobTest {
    private final DemandAlertService alerts = mock(DemandAlertService.class);

    private static DemandAlertProperties switched(boolean on) {
        return new DemandAlertProperties(on, 25, 30, 30, "", 500, 50);
    }

    @Test
    void doesNothingWhileSwitchedOff() {
        new DemandAlertJob(alerts, switched(false)).run();

        verify(alerts, never()).run();
    }

    @Test
    void runsWhenSwitchedOnAndSwallowsAFailure() {
        when(alerts.run()).thenReturn(2).thenThrow(new IllegalStateException("database down"));
        DemandAlertJob job = new DemandAlertJob(alerts, switched(true));

        job.run();
        job.run();

        verify(alerts, org.mockito.Mockito.times(2)).run();
    }
}
