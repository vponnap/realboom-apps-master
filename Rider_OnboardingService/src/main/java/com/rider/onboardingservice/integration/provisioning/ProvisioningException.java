package com.rider.onboardingservice.integration.provisioning;

/** Thrown when creating the Rider_UAM account (or a downstream profile row) for an approved
 *  onboarding submission fails -- see AccountProvisioningService. */
public class ProvisioningException extends RuntimeException {
    public ProvisioningException(String message) {
        super(message);
    }

    public ProvisioningException(String message, Throwable cause) {
        super(message, cause);
    }
}
