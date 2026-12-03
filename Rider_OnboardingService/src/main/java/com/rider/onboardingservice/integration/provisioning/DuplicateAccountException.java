package com.rider.onboardingservice.integration.provisioning;

/**
 * Rider_UAM refused to register an account because one already uses the phone number or the email (HTTP 409). It is a
 * {@link ProvisioningException} for every caller that does not care, and a type of its own for the one that can look the
 * account up and, when it is certainly the same person's, reuse it instead of failing the approval.
 */
public class DuplicateAccountException extends ProvisioningException {
    public DuplicateAccountException(String message) {
        super(message);
    }
}
