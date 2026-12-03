package com.railcab.train.reportjob;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class VirtualThreadReportJobDispatcherTest {

    @Test
    void neverRunsMoreJobsThanTheLimitAndFreesThePermitWhenAJobEnds() throws InterruptedException {
        ReportJobRunner runner = mock(ReportJobRunner.class);
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger finished = new AtomicInteger();
        doAnswer(call -> {
            started.countDown();
            release.await(5, TimeUnit.SECONDS);
            finished.incrementAndGet();
            return null;
        }).when(runner).run(anyLong());
        VirtualThreadReportJobDispatcher dispatcher = new VirtualThreadReportJobDispatcher(runner,
                new ReportJobProperties(null, 2, null, null, null, null, null, null, null, null));

        assertThat(dispatcher.dispatch(1)).isTrue();
        assertThat(dispatcher.dispatch(2)).isTrue();
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(dispatcher.dispatch(3)).as("both workers are busy").isFalse();

        release.countDown();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (finished.get() < 2 && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(finished.get()).isEqualTo(2);
        assertThat(dispatcher.dispatch(4)).as("a permit was freed").isTrue();
        dispatcher.shutdown();
    }
}
