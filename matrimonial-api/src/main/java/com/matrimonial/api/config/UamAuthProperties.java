package com.matrimonial.api.config;

import com.matrimonial.api.util.ApplicationCodeConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Switches this API from its own sign-in to the platform identity service (Rider_UAM). On by default. When on, access tokens come from UAM, are signed with UAM's secret, and must list
 * {@link #applicationCode} in their {@code apps} claim.
 */
@Data
@ConfigurationProperties(prefix = "app.security.uam")
public class UamAuthProperties {

    private boolean enabled = true;

    /** UAM's JWT signing secret ({@code JWT_SECRET} on UAM). Required when {@link #enabled}. */
    private String jwtSecret;

    /** UAM's token issuer ({@code UAM_JWT_ISSUER} on UAM). */
    private String issuer = "railcab-uam";

    /**
     * The code this application has in UAM's application catalogue (default
     * {@value ApplicationCodeConstants#MATRIMONY_APPLICATION_CODE}); a token without it in {@code apps} is refused. Several codes
     * may be listed, separated by commas; the first is the one given to accounts this API creates.
     */
    private String applicationCode = ApplicationCodeConstants.MATRIMONY_APPLICATION_CODE;

    /**
     * UAM roles that act as matrimony operations staff (OPS). A name may start or end with {@code *} to match a pattern, for
     * example {@code *_ADMIN} for the administrator role every organization gets (its code is the organization's code plus _ADMIN).
     */
    private List<String> opsRoles = List.of("SUPER_ADMIN", "ADMIN", "OPS", "*_ADMIN");

    /** Every application code a token may carry to be accepted. */
    public List<String> applicationCodes() {
        return java.util.Arrays.stream(applicationCode.split(",")).map(String::trim).filter(code -> !code.isEmpty()).toList();
    }

    /** The code given to accounts this API creates: the first of {@link #applicationCodes()}. */
    public String primaryApplicationCode() {
        List<String> codes = applicationCodes();
        return codes.isEmpty() ? ApplicationCodeConstants.MATRIMONY_APPLICATION_CODE : codes.get(0);
    }

    /**
     * The code to give a new account: {@code requested} (the caller's profile code) when it is one of {@link #applicationCodes()},
     * otherwise {@link #primaryApplicationCode()}.
     */
    public String resolveApplicationCode(String requested) {
        if (requested == null || requested.isBlank()) {
            return primaryApplicationCode();
        }
        return applicationCodes().stream().filter(code -> code.equalsIgnoreCase(requested.trim())).findFirst()
                .orElseGet(this::primaryApplicationCode);
    }

    /** True when a UAM role code is one of the operations roles (an exact name, or a {@code *} pattern). */
    public boolean isOpsRole(String roleCode) {
        String role = roleCode.toUpperCase(java.util.Locale.ROOT);
        for (String configured : opsRoles) {
            String pattern = configured.trim().toUpperCase(java.util.Locale.ROOT);
            if (pattern.length() > 1 && pattern.startsWith("*") && role.endsWith(pattern.substring(1))) {
                return true;
            }
            if (pattern.length() > 1 && pattern.endsWith("*") && role.startsWith(pattern.substring(0, pattern.length() - 1))) {
                return true;
            }
            if (pattern.equals(role)) {
                return true;
            }
        }
        return false;
    }
}
