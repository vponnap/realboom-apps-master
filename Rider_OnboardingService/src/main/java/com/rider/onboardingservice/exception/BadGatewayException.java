package com.rider.onboardingservice.exception;

/**
 * 502-mapped exception for read paths that call out to Rider_WorkflowService and must
 * degrade gracefully (e.g. GET /api/v1/onboarding/admin/onboarding-reviews, an admin dashboard poll) rather
 * than surface a raw 500/opaque failure when WorkflowService is unreachable.
 */
public class BadGatewayException extends RuntimeException {
    public BadGatewayException(String message) {
        super(message);
    }
}
