package com.railcab.train.lock;

import com.railcab.train.persistence.mongo.MongoPersistenceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MongoPersistenceTest
class MongoSchedulerLockTest {

    @Autowired
    private MongoTemplate mongo;
    @Autowired
    private SchedulerLock injected;

    @BeforeEach
    void clean() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), "scheduler_locks");
    }

    @Test
    void springBeanIsTheMongoLock() {
        assertThat(injected).isInstanceOf(MongoSchedulerLock.class);
        assertThat(injected.tryAcquire("bean-job", 5000)).isTrue();
    }

    @Test
    void secondInstanceIsRefusedWhileLeaseIsLiveAndHolderCanRenew() {
        MongoSchedulerLock a = new MongoSchedulerLock(mongo, "node-a");
        MongoSchedulerLock b = new MongoSchedulerLock(mongo, "node-b");
        assertThat(a.tryAcquire("job", 10_000)).isTrue();
        assertThat(b.tryAcquire("job", 10_000)).isFalse();
        assertThat(a.tryAcquire("job", 10_000)).isTrue();
        assertThat(b.tryAcquire("other-job", 10_000)).isTrue();
    }

    @Test
    void exactlyOneOfManyRacingThreadsWins() throws Exception {
        int threads = 8;
        for (int round = 0; round < 5; round++) {
            String name = "race-" + round;
            List<MongoSchedulerLock> locks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                locks.add(new MongoSchedulerLock(mongo, "node-" + i));
            }
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (MongoSchedulerLock lock : locks) {
                results.add(pool.submit(() -> {
                    start.await();
                    return lock.tryAcquire(name, 30_000);
                }));
            }
            start.countDown();
            int winners = 0;
            for (Future<Boolean> f : results) {
                if (f.get()) {
                    winners++;
                }
            }
            pool.shutdown();
            assertThat(winners).as("winners in round %d", round).isEqualTo(1);
        }
    }

    @Test
    void expiredLeaseCanBeTakenOver() throws Exception {
        MongoSchedulerLock a = new MongoSchedulerLock(mongo, "node-a");
        MongoSchedulerLock b = new MongoSchedulerLock(mongo, "node-b");
        assertThat(a.tryAcquire("job", 100)).isTrue();
        Thread.sleep(250);
        assertThat(b.tryAcquire("job", 10_000)).isTrue();
        assertThat(a.tryAcquire("job", 10_000)).isFalse();
    }

    @Test
    void releaseByHolderFreesTheLeaseButNonHolderIsIgnored() {
        MongoSchedulerLock a = new MongoSchedulerLock(mongo, "node-a");
        MongoSchedulerLock b = new MongoSchedulerLock(mongo, "node-b");
        assertThat(a.tryAcquire("job", 60_000)).isTrue();
        b.release("job");
        assertThat(b.tryAcquire("job", 60_000)).isFalse();
        a.release("job");
        assertThat(b.tryAcquire("job", 60_000)).isTrue();
        b.release("never-taken");
    }

    @Test
    void ttlMustBePositive() {
        MongoSchedulerLock a = new MongoSchedulerLock(mongo, "node-a");
        assertThatThrownBy(() -> a.tryAcquire("job", 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
