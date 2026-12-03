package com.rider.workflowservice.changerequest;

/**
 * The one outbound call of the change request feature: telling the owner of the data to apply an approved change.
 * An interface so tests (and any other transport) can stand in for HTTP.
 */
public interface ChangeRequestApplyClient {

    /**
     * Sends {@code payload} to {@code callbackUrl}. Never throws for a bad answer; returns it as an {@link ApplyResult}.
     *
     * @param callbackUrl the owner's endpoint
     * @param payload     what to apply
     * @return APPLIED, STALE or FAILED
     */
    ApplyResult apply(String callbackUrl, ApplyPayload payload);
}
