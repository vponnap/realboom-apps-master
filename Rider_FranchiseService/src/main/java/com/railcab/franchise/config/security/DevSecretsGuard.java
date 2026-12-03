package com.railcab.franchise.config.security;

import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Refuses to start when the secrets in use are the public placeholders of {@code application-dev.properties} while the
 * {@code dev} profile is not active. Anyone reading the repository knows those values, so a deployment that forgot to set
 * its own {@code JWT_SECRET} / {@code RIDER_INTERNAL_SERVICE_TOKEN} could otherwise have UAM tokens forged against it.
 */
@Component
public class DevSecretsGuard {

    public DevSecretsGuard(Environment environment, @Value("${franchise.auth.jwt-secret:}") String jwtSecret,
                           @Value("${rider.internal.service-token:}") String serviceToken) {
        check(environment.acceptsProfiles(Profiles.of(SecurityConstants.DEV_PROFILE)), jwtSecret, serviceToken);
    }

    /**
     * @throws IllegalStateException when a known development secret is configured outside the dev profile
     */
    static void check(boolean devProfileActive, String jwtSecret, String serviceToken) {
        if (devProfileActive) {
            return;
        }
        Set<String> known = SecurityConstants.KNOWN_DEV_SECRETS;
        if (known.contains(jwtSecret) || known.contains(serviceToken)) {
            throw new IllegalStateException("A development placeholder is configured as the JWT secret or the service token, but the "
                    + SecurityConstants.DEV_PROFILE + " profile is not active. Set JWT_SECRET and RIDER_INTERNAL_SERVICE_TOKEN to real secrets.");
        }
    }
}
