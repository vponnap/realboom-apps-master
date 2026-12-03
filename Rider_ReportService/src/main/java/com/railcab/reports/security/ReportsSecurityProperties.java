package com.railcab.reports.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Security settings of the service ({@code railcab.reports.security.*}).
 *
 * @param gatewayForwardKey          the secret the API gateway adds as {@code X-Gateway-Token} on every forwarded
 *                                   request; there is deliberately no default, so a missing value fails the start
 * @param unresolvedRestrictionPolicy what to do with a report that is restricted by an attribute this service can no
 *                                   longer resolve (department or user group, which the original service read from the
 *                                   identity provider); {@code DENY} (default) hides the report from users who are not
 *                                   matched by user id or role, {@code ALLOW} treats such a restriction as satisfied
 *                                   (the original service did the same whenever a user had no department or group)
 */
@Validated
@ConfigurationProperties(prefix = "railcab.reports.security")
public record ReportsSecurityProperties(
        @NotBlank String gatewayForwardKey,
        @NotNull @DefaultValue("DENY") UnresolvedRestrictionPolicy unresolvedRestrictionPolicy) {

    /** Policy for report restrictions on department / user group, see {@link ReportsSecurityProperties}. */
    public enum UnresolvedRestrictionPolicy {
        /** Fail closed: a department/group restriction matches nobody. */
        DENY,
        /** Treat a department/group restriction as satisfied (the report stays visible). */
        ALLOW
    }
}
