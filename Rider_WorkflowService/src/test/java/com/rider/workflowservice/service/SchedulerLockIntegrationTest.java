package com.rider.workflowservice.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One instance at a time runs a job: the lease is taken atomically, runs out if the holder dies, and can be given back. */
@SpringBootTest
class SchedulerLockIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SchedulerLock thisInstance;

    @Test
    void aSecondInstanceCannotTakeALeaseThatIsHeldAndTakesItOnceItRunsOutOrIsReleased() throws InterruptedException {
        SchedulerLock other = new SchedulerLock(jdbc);

        assertTrue(thisInstance.tryAcquire("lock-test-a", 60_000));
        assertFalse(other.tryAcquire("lock-test-a", 60_000), "held by the first instance");
        assertFalse(thisInstance.tryAcquire("lock-test-a", 60_000), "not re-entrant within the lease");

        thisInstance.release("lock-test-a");
        assertTrue(other.tryAcquire("lock-test-a", 60_000), "taken once released");

        // A holder that never releases (it died): the lease runs out and another instance takes over.
        assertTrue(thisInstance.tryAcquire("lock-test-b", 150));
        assertFalse(other.tryAcquire("lock-test-b", 150));
        Thread.sleep(250);
        assertTrue(other.tryAcquire("lock-test-b", 60_000));
    }

    @Test
    void leasesWithDifferentNamesAreIndependentAndOnlyTheHolderCanRelease() {
        SchedulerLock other = new SchedulerLock(jdbc);

        assertTrue(thisInstance.tryAcquire("lock-test-c", 60_000));
        assertTrue(other.tryAcquire("lock-test-d", 60_000));

        other.release("lock-test-c");          // not the holder: no effect
        assertFalse(other.tryAcquire("lock-test-c", 60_000));
    }

    @Test
    void manyInstancesRacingForTheSameLeaseProduceExactlyOneWinner() throws Exception {
        int contenders = 8;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(contenders);
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Boolean>> results = new java.util.ArrayList<>();
        for (int i = 0; i < contenders; i++) {
            SchedulerLock instance = new SchedulerLock(jdbc);
            results.add(pool.submit(() -> {
                go.await();
                return instance.tryAcquire("lock-test-race", 60_000);
            }));
        }
        go.countDown();
        long winners = 0;
        for (var result : results) {
            if (result.get()) winners++;
        }
        pool.shutdown();
        org.junit.jupiter.api.Assertions.assertEquals(1, winners);
    }
}
