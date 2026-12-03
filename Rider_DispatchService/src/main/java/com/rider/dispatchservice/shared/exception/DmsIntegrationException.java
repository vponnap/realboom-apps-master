package com.rider.dispatchservice.shared.exception;

/**
 * Raised when a call to the DMS (document storage) service fails or is unreachable.
 *
 * Deliberately NOT swallowed the way LocationServiceClient/RideServiceClient's read-only,
 * best-effort lookups are (those degrade to an empty/default result because they only
 * enrich an otherwise-complete response). Document upload — and the document list this
 * service's own endpoint exists to serve — is the entire point of the calling request:
 * silently returning an empty/successful-looking result would tell a driver their KYC
 * document upload succeeded when it did not. GlobalExceptionHandler maps this to
 * HTTP 502 (Bad Gateway), signalling an upstream dependency failure rather than bad
 * input from the caller.
 */
public class DmsIntegrationException extends RuntimeException {
    public DmsIntegrationException(String message) {
        super(message);
    }
}
