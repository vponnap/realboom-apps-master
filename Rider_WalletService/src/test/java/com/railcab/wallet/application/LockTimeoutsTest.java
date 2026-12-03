package com.railcab.wallet.application;

import com.railcab.wallet.common.GlobalExceptionHandler;
import com.railcab.wallet.domain.WalletErrorCode;
import jakarta.persistence.LockTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class LockTimeoutsTest {

    @Test
    void recognisesLockTimeoutsByTypeAndBySqlState() {
        assertThat(LockTimeouts.isLockTimeout(new CannotAcquireLockException("x"))).isTrue();
        assertThat(LockTimeouts.isLockTimeout(new LockTimeoutException("x"))).isTrue();
        assertThat(LockTimeouts.isLockTimeout(new RuntimeException("wrapped",
                new IllegalStateException(new SQLException("canceling statement due to lock timeout", "55P03"))))).isTrue();
    }

    @Test
    void deadlocksAndOtherFailuresAreNotLockTimeouts() {
        assertThat(LockTimeouts.isLockTimeout(new DeadlockLoserDataAccessException("x",
                new SQLException("deadlock", "40P01")))).isFalse();
        assertThat(LockTimeouts.isLockTimeout(new RuntimeException(new SQLException("other", "23505")))).isFalse();
        assertThat(LockTimeouts.isLockTimeout(new IllegalStateException())).isFalse();
        assertThat(LockTimeouts.isLockTimeout(null)).isFalse();
    }

    @Test
    void busyIsAConflictLikeTheOtherRetryableBusinessRefusals() {
        assertThat(GlobalExceptionHandler.statusOf(WalletErrorCode.BUSY)).isEqualTo(HttpStatus.CONFLICT);
    }
}
