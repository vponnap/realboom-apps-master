package com.railcab.train.lock;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SchedulerLockTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final JdbcSchedulerLock lock = new JdbcSchedulerLock(jdbc, "node-a");

    @Test
    void acquiredWhenTheUpsertTouchesOneRow() {
        when(jdbc.update(eq(SchedulerLockConstants.ACQUIRE_SQL), eq("job"), eq("node-a"), eq(5000L))).thenReturn(1);
        assertThat(lock.tryAcquire("job", 5000)).isTrue();
    }

    @Test
    void notAcquiredWhenAnotherHolderHasALiveLease() {
        when(jdbc.update(eq(SchedulerLockConstants.ACQUIRE_SQL), eq("job"), eq("node-a"), eq(5000L))).thenReturn(0);
        assertThat(lock.tryAcquire("job", 5000)).isFalse();
    }

    @Test
    void databaseFailureCountsAsNotAcquired() {
        when(jdbc.update(eq(SchedulerLockConstants.ACQUIRE_SQL), any(), any(), any()))
                .thenThrow(new DataAccessResourceFailureException("down"));
        assertThat(lock.tryAcquire("job", 5000)).isFalse();
    }

    @Test
    void ttlMustBePositive() {
        assertThatThrownBy(() -> lock.tryAcquire("job", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void releaseOnlyTouchesOwnLease() {
        lock.release("job");
        verify(jdbc).update(SchedulerLockConstants.RELEASE_SQL, "job", "node-a");
    }

    @Test
    void acquireSqlIsAnAtomicConditionalUpsert() {
        assertThat(SchedulerLockConstants.ACQUIRE_SQL).contains("ON CONFLICT (name) DO UPDATE")
                .contains("locked_until < now() OR scheduler_locks.holder");
    }
}
