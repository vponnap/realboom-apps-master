package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a suspended (ops-only, permanently deactivated by another ops user)
 * account attempts to log in - distinct from the customer-facing, self-reversing
 * DEACTIVATED status, which login itself flips back to ACTIVE. SUSPENDED never
 * auto-reactivates; only another ops user can lift it (not yet built - reactivation
 * isn't part of this slice).
 */
public class AccountSuspendedException extends ApiException {
    public AccountSuspendedException() {
        super(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "This account has been suspended");
    }
}
