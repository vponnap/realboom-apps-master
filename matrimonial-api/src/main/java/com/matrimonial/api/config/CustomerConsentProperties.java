package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of the customer consent record (DPDP Act 2023) for customers an agent creates. */
@Data
@ConfigurationProperties(prefix = "app.customer-consent")
public class CustomerConsentProperties {

    /**
     * Whether an agent-created customer needs a recorded PROFILE_PUBLISH consent before the account is activated. Off by default
     * so existing onboarding keeps working until the agents' consent step is rolled out; switch it on afterwards.
     */
    private boolean requiredForActivation = false;

    /** The privacy notice version a consent is recorded against. */
    private String noticeVersion = "1";
}
