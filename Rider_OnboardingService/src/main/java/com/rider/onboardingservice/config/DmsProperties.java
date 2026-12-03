package com.rider.onboardingservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * How this service files applicant documents in Rider_DMS ({@code onboarding.dms.*}).
 *
 * @param defaultTenantId organization id stamped on an applicant's upload when the submission was created without one (no
 *                        organization was chosen or offered at sign-up). Rider_DMS refuses an upload that has an identity but
 *                        no organization, and an applicant has no session to take one from. Must be the id of the platform's
 *                        default organization: {@code default} where UAM's migration created it (Postgres), the generated id
 *                        in Mongo mode. A blank value (an environment variable set but empty) means {@code default}
 */
@ConfigurationProperties(prefix = "onboarding.dms")
public record DmsProperties(@DefaultValue(DmsProperties.FALLBACK_TENANT_ID) String defaultTenantId) {

    /** Id of the default organization where UAM's migration created it. */
    public static final String FALLBACK_TENANT_ID = "default";

    /** Normalises a blank value to {@link #FALLBACK_TENANT_ID}, so a misconfigured environment never sends no organization. */
    public DmsProperties {
        defaultTenantId = StringUtils.hasText(defaultTenantId) ? defaultTenantId.trim() : FALLBACK_TENANT_ID;
    }
}
