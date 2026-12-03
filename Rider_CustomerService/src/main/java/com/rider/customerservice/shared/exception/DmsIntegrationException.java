package com.rider.customerservice.shared.exception;

/**
 * Raised when a call to the DMS (document storage) service fails or is unreachable.
 *
 * Deliberately NOT swallowed the way a best-effort enrichment read elsewhere in this
 * platform (e.g. Rider_DispatchService's LocationServiceClient) degrades to an empty/
 * default result — profile-photo upload/lookup IS the entire point of the request that
 * triggers it, so silently returning a successful-looking result would tell the mobile
 * app the upload went through when it did not. GlobalExceptionHandler maps this to
 * HTTP 502 (Bad Gateway): an upstream dependency failure, not bad input from the caller.
 */
public class DmsIntegrationException extends RuntimeException {
    public DmsIntegrationException(String message) {
        super(message);
    }
}
