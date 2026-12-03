package com.rider.driverearningsservice.shared.exception;

/**
 * Raised by any outbound client (RideServiceClient/CustomerServiceClient/
 * DispatchServiceClient) when the upstream service is unreachable or rejects the call —
 * mapped to 502 by GlobalExceptionHandler, mirroring Rider_CustomerService's
 * RideServiceIntegrationException/DmsIntegrationException handling.
 */
public class UpstreamServiceException extends RuntimeException {
    public UpstreamServiceException(String message) {
        super(message);
    }
}
