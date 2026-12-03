package com.rider.workflowservice.changerequest;

/**
 * How the owner answered an apply call.
 *
 * @param outcome what happened
 * @param detail  a short reason for a failure (never a secret or a response body); null otherwise
 */
public record ApplyResult(Outcome outcome, String detail) {

    /** The owner applied the change (HTTP 2xx). */
    public static ApplyResult applied() {
        return new ApplyResult(Outcome.APPLIED, null);
    }

    /** The owner's current value no longer matches {@code before} (HTTP 409). */
    public static ApplyResult stale() {
        return new ApplyResult(Outcome.STALE, null);
    }

    /** Anything else: the owner was unreachable, slow or failed; worth retrying. */
    public static ApplyResult failed(String detail) {
        return new ApplyResult(Outcome.FAILED, detail);
    }

    /** The three ways an apply call can end. */
    public enum Outcome { APPLIED, STALE, FAILED }
}
