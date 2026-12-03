package com.railcab.wallet.application;

import jakarta.persistence.LockTimeoutException;
import org.springframework.dao.CannotAcquireLockException;

import java.sql.SQLException;

/** Recognises a row-lock wait that expired (as opposed to a deadlock or a serialization failure). */
public final class LockTimeouts {

    private LockTimeouts() {
    }

    /**
     * @param failure an exception thrown while a posting transaction ran
     * @return true when it, or any cause, is a lock timeout: Spring's {@link CannotAcquireLockException}, JPA's
     * {@link LockTimeoutException} or a {@link SQLException} with SQLSTATE 55P03. Deadlocks (40P01) are not.
     */
    public static boolean isLockTimeout(Throwable failure) {
        Throwable current = failure;
        for (int depth = 0; current != null && depth < 20; depth++) {
            if (current instanceof CannotAcquireLockException || current instanceof LockTimeoutException
                    || current instanceof SQLException sql
                    && WalletApplicationConstants.SQLSTATE_LOCK_NOT_AVAILABLE.equals(sql.getSQLState())) {
                return true;
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return false;
    }
}
