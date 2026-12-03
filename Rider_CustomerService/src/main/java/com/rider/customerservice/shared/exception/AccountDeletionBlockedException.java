package com.rider.customerservice.shared.exception;

/**
 * Raised by {@code CustomerService#deleteAccount} when the account-deletion safety guards
 * refuse to proceed: the customer has an active ride, has a non-zero wallet balance, or
 * either check could not be completed (Rider_RideService/Rider_PaymentService unreachable or
 * erroring).
 * <p>
 * The unreachable/erroring case is deliberately treated the SAME as an actual active-ride or
 * non-zero-balance finding — i.e. this is a <b>fail-closed</b> safety guard, not a best-effort
 * enrichment read. Contrast with the read-only-enrichment idiom used elsewhere in this
 * platform (e.g. Rider_RideService's {@code lookupDriverSummary}/Rider_DispatchService's
 * LocationServiceClient, which degrade to a null/empty result on failure): those are cosmetic
 * — a missing driver-summary or route just means slightly less detail in a response. Here,
 * silently proceeding with the hard delete when we simply don't know whether the customer has
 * an active ride or money sitting in their wallet could permanently destroy the only record
 * that ride/balance was ever tied to. An unresolved failure is treated as "assume the worst"
 * rather than "assume it's fine", and the caller is told to retry once the dependency is back.
 * <p>
 * GlobalExceptionHandler maps this to HTTP 409 (Conflict): the request is well-formed and the
 * caller is who they say they are, but the action isn't allowed given the account's current
 * state — the same "not allowed in current state" category Rider_RideService's cancellation
 * guard (BookingException) and this platform's other state-machine guards represent, distinct
 * from a plain 400 (bad input) or 502 (upstream integration failure with no safety semantics).
 */
public class AccountDeletionBlockedException extends RuntimeException {
    public AccountDeletionBlockedException(String message) {
        super(message);
    }
}
