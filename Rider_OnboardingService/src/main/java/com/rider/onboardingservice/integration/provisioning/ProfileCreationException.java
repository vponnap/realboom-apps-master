package com.rider.onboardingservice.integration.provisioning;

/**
 * The Rider_UAM account WAS created but the type-specific profile row (Rider_CustomerService /
 * Rider_DispatchService) could not be. Carries the new user id so the caller can persist it on the
 * submission -- a retry then skips account creation (UAM would reject the duplicate) and only
 * creates the missing profile.
 */
public class ProfileCreationException extends ProvisioningException {

    private final String userId;

    public ProfileCreationException(String userId, String message) {
        super(message);
        this.userId = userId;
    }

    public String getUserId() {
        return userId;
    }
}
